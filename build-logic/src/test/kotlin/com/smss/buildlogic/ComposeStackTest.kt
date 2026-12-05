package com.smss.buildlogic

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * platform-compose#02: the Compose infrastructure stack, checked on the resolved Compose model
 * (`docker compose config`) and on the bootstrap material. Skipped when the Docker CLI is absent.
 * The running-stack counterpart of every check is deploy/scripts/stack-smoke-test.sh.
 */
class ComposeStackTest {

    private val deploy = File(repoRoot, "deploy")
    private val services: List<String> =
        File(deploy, "bootstrap/services.list").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    private val infra = listOf(
        "postgres", "reporting-postgres", "keycloak", "temporal", "temporal-ui", "etcd", "apisix",
        "vault", "objectstore", "clamav", "reposilite",
    )
    private val oneShots = listOf("credentials-init", "vault-bootstrap", "objectstore-bootstrap", "objectstore-users", "apisix-routes")

    private fun composeConfig(vararg extra: String): JsonNode? {
        val compose = File(deploy, "docker-compose.yml")
        val cmd = listOf("docker", "compose") + extra + listOf("-f", compose.path, "--profile", "av", "--profile", "obs", "config", "--format", "json")
        val proc = try {
            ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        } catch (e: java.io.IOException) {
            return null
        }
        val json = proc.inputStream.bufferedReader().readText()
        if (!proc.waitFor(60, TimeUnit.SECONDS) || proc.exitValue() != 0) return null
        return ObjectMapper().readTree(json)
    }

    private fun config(): JsonNode {
        val c = composeConfig()
        assumeTrue(c != null, "docker compose CLI not available")
        return c!!
    }

    private fun mib(limit: JsonNode): Long = limit.asString().toLong() / (1024 * 1024)

    @Test
    fun PC02_everyD14InfrastructureContainerHasAHealthCheckAndTheStackFitsTheDevBudget() {
        val svc = config().path("services")
        for (name in infra) {
            val s = svc.path(name)
            assertFalse(s.isMissingNode, "$name is in the Compose project")
            assertFalse(s.path("healthcheck").path("test").isMissingNode, "$name has a health check")
            assertFalse(s.path("mem_limit").isMissingNode, "$name has a memory cap")
        }
        for (name in oneShots) {
            assertEquals("no", svc.path(name).path("restart").asString(), "$name is a one-shot")
        }
        // Developer machine budget (README): Docker gets 16 GB; all long-running containers of every
        // profile together must leave >= 4 GB headroom for the Docker VM and host builds.
        val total = svc.properties().filter { (n, _) -> n !in oneShots }.sumOf { (_, s) -> mib(s.path("mem_limit")) }
        assertTrue(total <= 12 * 1024, "all profiles together cap at $total MiB, budget 12288 MiB")
    }

    @Test
    fun PC02_keycloakRealmImportHasRoleTemplatesAndAClientCredentialsClientPerService() {
        val realm = ObjectMapper().readTree(File(deploy, "keycloak/import/smss-realm.json"))
        assertEquals("smss", realm.path("realm").asString())
        val roles = mutableListOf<String>()
        for (role in realm.path("roles").path("realm").values()) roles += role.path("name").asString()
        for (r in listOf("field-officer", "branch-manager", "accountant", "credit-approver", "finance-lead",
            "compliance-officer", "mlro", "mfi-admin", "internal-auditor", "smss-service")) {
            assertTrue(r in roles, "role template $r in $roles")
        }
        val clients = realm.path("clients").associateBy { it.path("clientId").asString() }
        for (s in services) {
            val c = clients[s] ?: error("client $s missing")
            assertTrue(c.path("serviceAccountsEnabled").asBoolean(), "$s: client credentials enabled")
            assertFalse(c.path("publicClient").asBoolean(), "$s: confidential")
            assertFalse(c.path("standardFlowEnabled").asBoolean(), "$s: no browser flow")
            // no secret committed: the value is a placeholder filled from the generated volume at start
            assertEquals("\${SMSS_CLIENT_SECRET_" + s.uppercase().replace('-', '_') + "}", c.path("secret").asString())
        }
        val tenantScope = realm.path("clientScopes").first { it.path("name").asString() == "smss-tenant" }
        assertTrue(tenantScope.path("protocolMappers").any { it.path("config").path("claim.name").asString() == "mfi_id" }, "mfi_id claim")
        // the keycloak container imports this realm and receives the generated credentials
        val kc = config().path("services").path("keycloak")
        assertTrue(kc.path("volumes").any { it.path("target").asString() == "/opt/keycloak/data/import" })
        assertTrue(kc.path("depends_on").has("credentials-init"))
    }

    @Test
    fun PC02_databaseBootstrapCreatesOneNonSuperuserRolePerServiceWithoutBypassRlsAndSupportsLevel3Databases() {
        val script = File(deploy, "postgres/scripts/service-schemas.sh").readText()
        assertTrue(Regex("ALTER ROLE \\\$svc NOSUPERUSER NOBYPASSRLS").containsMatchIn(script), "roles are NOSUPERUSER NOBYPASSRLS (FR-PLT-011)")
        assertTrue("CREATE SCHEMA IF NOT EXISTS \$svc AUTHORIZATION \$svc" in script, "one schema per service, owned by its role")
        val code = script.lines().filterNot { it.trimStart().startsWith("#") }.joinToString("\n")
        assertFalse(Regex("(?<!NO)BYPASSRLS|(?<!NO)SUPERUSER").containsMatchIn(code), "never grants BYPASSRLS or SUPERUSER")
        assertTrue(File(deploy, "postgres/scripts/create-mfi-database.sh").readText().contains("service-schemas.sh \"\$DB\""),
            "level 3 database gets the same service schemas")
        val pg = config().path("services").path("postgres")
        assertTrue(pg.path("volumes").any { it.path("target").asString() == "/opt/smss" }, "scripts mounted for exec")
    }

    @Test
    fun PC02_vaultBootstrapProvidesPerServiceSecretsAndFieldEncryptionKeysWithNothingCommitted() {
        val script = File(deploy, "vault/bootstrap.sh").readText()
        assertTrue("transit/keys/smss-field-encryption" in script && "transit/keys/smss-field-search" in script, "FR-SHR-090 keys")
        assertTrue("secret/smss/\$svc" in script, "per-service secret path")
        val c = config().path("services")
        assertEquals("service_completed_successfully",
            c.path("vault-bootstrap").path("depends_on").path("credentials-init").path("condition").asString())
        // credentials are generated into a named volume, never written into the repository
        assertTrue(c.path("credentials-init").path("volumes").any { it.path("type").asString() == "volume" && it.path("target").asString() == "/creds" })
        val tracked = deploy.walkTopDown().filter { it.isFile }
            .filter { it.extension in setOf("pem", "key", "crt", "p12", "jks") || it.name.startsWith(".env") && it.name != ".env.example" }
            .toList()
        assertTrue(tracked.isEmpty(), "no key or credential files under deploy/: $tracked")
    }

    @Test
    fun PC02_objectStoreBootstrapCreatesServiceBucketsIncludingAnObjectLockBucketForAuditRoots() {
        val script = File(deploy, "objectstore/bootstrap.sh").readText()
        assertTrue(Regex("create-bucket --bucket \"\\\$WORM\" --object-lock-enabled-for-bucket").containsMatchIn(script), "WORM bucket")
        assertTrue("WORM=smss-audit-roots" in script)
        for (b in listOf("smss-cdc-archive", "smss-documents", "smss-reports", "smss-backups")) assertTrue(b in script, b)
        assertEquals("service_healthy",
            config().path("services").path("objectstore-bootstrap").path("depends_on").path("objectstore").path("condition").asString())
    }

    @Test
    fun SEC_rootVaultTokenStaysOnVaultAndBootstrapAndEachServiceMountsOnlyItsOwnScopedToken() {
        val c = config().path("services")
        val rootHolders = c.properties().filter { (_, s) ->
            val env = s.path("environment")
            env.path("VAULT_TOKEN").isString || env.path("VAULT_DEV_ROOT_TOKEN_ID").isString
        }.map { it.key }.toSet()
        assertEquals(setOf("vault", "vault-bootstrap"), rootHolders, "only vault and vault-bootstrap hold the root token")
        for (s in services) {
            val e = c.path(s)
            assertEquals("/run/smss-vault/token", e.path("environment").path("VAULT_TOKEN_FILE").asString(), "$s: VAULT_TOKEN_FILE")
            val mounts = e.path("volumes").filter { it.path("source").asString() == "vault-tokens" }
            assertEquals(1, mounts.size, "$s mounts vault-tokens once")
            assertEquals(s, mounts[0].path("volume").path("subpath").asString(), "$s mounts only its own token subpath")
            assertTrue(mounts[0].path("read_only").asBoolean(), "$s: token mount read-only")
            assertTrue(e.path("volumes").none { it.path("source").asString() in setOf("bootstrap-creds", "objectstore-creds") },
                "$s sees no other credentials")
        }
        val script = File(deploy, "vault/bootstrap.sh").readText()
        assertTrue(Regex("""vault token create -orphan -policy="smss-\${'$'}svc"""").containsMatchIn(script), "token bound to smss-<svc>")
        assertTrue("> \"\$dir/token.new\"" in script && "dir=\"\$TOKENS/\$svc\"" in script, "token written to the service's own dir")
        val template = File(deploy, "templates/service.compose.yml").readText()
        assertTrue("VAULT_TOKEN:" !in template && "subpath: __SERVICE__" in template, "template mounts its own token subpath")
    }

    @Test
    fun SEC_vaultStoresOnlyEachServicesScopedObjectStoreKeyNeverTheAdminKey() {
        val c = config().path("services")
        val vb = c.path("vault-bootstrap").path("environment")
        assertTrue(vb.path("S3_ACCESS_KEY").isMissingNode && vb.path("S3_SECRET_KEY").isMissingNode, "no admin key in vault-bootstrap")
        val script = File(deploy, "vault/bootstrap.sh").readText()
        assertTrue("s3.access-key=\"\$svc\"" in script && "s3.secret-key=\"\$(cat \"\$S3_CREDS/\$svc\")\"" in script)
        assertFalse("S3_ACCESS_KEY" in script || "S3_SECRET_KEY" in script, "admin key never written to Vault")
        // the admin key only on the object store and its two bootstrap jobs
        val adminHolders = c.properties().filter { (_, s) ->
            s.path("environment").path("S3_SECRET_KEY").isString || s.path("environment").path("RUSTFS_SECRET_KEY").isString
        }.map { it.key }.toSet()
        assertEquals(setOf("objectstore", "objectstore-bootstrap", "objectstore-users"), adminHolders)
        val users = c.path("objectstore-users")
        assertEquals("service_completed_successfully", users.path("depends_on").path("objectstore-bootstrap").path("condition").asString())
        assertTrue(users.path("volumes").any { it.path("source").asString() == "objectstore-creds" && it.path("read_only").asBoolean() })
    }

    private fun printPolicy(svc: String): JsonNode {
        val proc = ProcessBuilder("sh", File(deploy, "objectstore/users.sh").path, "--print-policy", svc).apply {
            environment()["BUCKETS_FILE"] = File(deploy, "objectstore/service-buckets.list").path
        }.redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText()
        assertTrue(proc.waitFor(30, TimeUnit.SECONDS) && proc.exitValue() == 0, out)
        return ObjectMapper().readTree(out)
    }

    /** Resources the policy grants [action] on with Allow, and whether an explicit Deny covers it. */
    private fun allowed(policy: JsonNode, action: String): List<String> =
        policy.path("Statement").filter { it.path("Effect").asString() == "Allow" && it.path("Action").any { a -> a.asString() == action } }
            .flatMap { it.path("Resource").values().map { r -> r.asString() } }

    private fun denied(policy: JsonNode, action: String, resource: String): Boolean =
        policy.path("Statement").any { st ->
            st.path("Effect").asString() == "Deny" && st.path("Action").any { it.asString() == action } &&
                st.path("Resource").any { r -> Regex("^" + Regex.escape(r.asString()).replace("*", "\\E.*\\Q") + "$").matches(resource) }
        }

    @Test
    fun SEC_eachServiceObjectStoreUserIsLimitedToItsBucketsOnlyAuditWritesAuditRootsAndNobodyDeletesOrBypassesRetention() {
        val buckets = File(deploy, "objectstore/service-buckets.list").readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }.map { it.trim().split(Regex("\\s+")) }
        for (s in services) {
            val p = printPolicy(s)
            val own = buckets.filter { it[0] == s }.map { it[1] }.toSet()
            val writable = allowed(p, "s3:PutObject").map { it.removePrefix("arn:aws:s3:::").removeSuffix("/*") }.toSet()
            assertEquals(own, writable, "$s writes only its own buckets")
            assertTrue(allowed(p, "s3:GetObject").all { r -> own.any { r == "arn:aws:s3:::$it/*" } }, "$s reads only its own buckets")
            for (a in listOf("s3:DeleteObject", "s3:DeleteObjectVersion", "s3:DeleteBucket", "s3:BypassGovernanceRetention",
                "s3:PutObjectRetention", "s3:PutObjectLegalHold", "s3:PutBucketObjectLockConfiguration")) {
                assertTrue(denied(p, a, "arn:aws:s3:::smss-audit-roots/x"), "$s: $a explicitly denied")
                assertTrue(allowed(p, a).isEmpty(), "$s: $a never allowed")
            }
            if (s == "audit") {
                assertEquals(setOf("smss-audit-roots"), writable)
                assertFalse(denied(p, "s3:PutObject", "arn:aws:s3:::smss-audit-roots/root"), "audit writes audit roots")
            } else {
                assertTrue(denied(p, "s3:PutObject", "arn:aws:s3:::smss-audit-roots/root"), "$s may not write audit roots")
            }
        }
    }

    private fun lockMode(env: Map<String, String>): Pair<Int, String> {
        val proc = ProcessBuilder("sh", File(deploy, "objectstore/bootstrap.sh").path, "--print-lock-mode").apply {
            environment().remove("AUDIT_ROOTS_LOCK_MODE"); environment().remove("SMSS_ENVIRONMENT")
            environment().putAll(env)
        }.redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText().trim()
        proc.waitFor(30, TimeUnit.SECONDS)
        return proc.exitValue() to out
    }

    @Test
    fun SEC_auditRootsLockModeIsConfigurableAndDefaultsToComplianceOutsideDev() {
        assertEquals(0 to "GOVERNANCE", lockMode(mapOf("SMSS_ENVIRONMENT" to "dev")))
        assertEquals(0 to "GOVERNANCE", lockMode(emptyMap()))
        for (e in listOf("test", "uat", "preprod", "demo")) assertEquals(0 to "COMPLIANCE", lockMode(mapOf("SMSS_ENVIRONMENT" to e)), e)
        assertEquals(0 to "COMPLIANCE", lockMode(mapOf("SMSS_ENVIRONMENT" to "dev", "AUDIT_ROOTS_LOCK_MODE" to "COMPLIANCE")))
        assertEquals(0 to "GOVERNANCE", lockMode(mapOf("SMSS_ENVIRONMENT" to "uat", "AUDIT_ROOTS_LOCK_MODE" to "GOVERNANCE")))
        assertTrue(lockMode(mapOf("AUDIT_ROOTS_LOCK_MODE" to "OFF")).first != 0, "unknown mode refused")
        // the Compose job gets the environment name and no hard-coded mode
        val env = config().path("services").path("objectstore-bootstrap").path("environment")
        assertEquals("", env.path("AUDIT_ROOTS_LOCK_MODE").asString())
        assertEquals("dev", env.path("SMSS_ENVIRONMENT").asString())
    }

    @Test
    fun PC02_apisixTerminatesTlsAndRoutesApiServiceV1WithPerUserAndPerMfiRateLimits() {
        val c = config().path("services")
        val apisix = c.path("apisix")
        assertTrue(apisix.path("ports").any { it.path("target").asInt() == 9443 }, "TLS listener published")
        val conf = File(deploy, "apisix/config.yaml").readText()
        assertTrue("- port: 9443" in conf && "smss-rate-limit" in conf)
        val routes = File(deploy, "apisix/routes.sh").readText()
        assertTrue("\\\"uri\\\": \\\"/api/\$svc/*\\\"" in routes, "one /api/<service>/* route per service")
        assertTrue("openid-connect" in routes && "smss-rate-limit" in routes && "/ssls/1" in routes)
        val plugin = File(deploy, "apisix/plugins/apisix/plugins/smss-rate-limit.lua").readText()
        assertTrue("\"Retry-After\"" in plugin && "return 429" in plugin && "claims.mfi_id" in plugin && "claims.sub" in plugin)
    }

    @Test
    fun PC02_everyServiceEntryFollowsTheTemplateOwnBuildReadinessCheckInfrastructureOnlyDependencies() {
        val c = config().path("services")
        val allowedDeps = (infra + oneShots).toSet()
        for (s in services) {
            val e = c.path(s)
            assertFalse(e.isMissingNode, "$s has a Compose entry")
            assertTrue(e.path("build").path("context").asString().endsWith("services/$s"), "$s: own build")
            assertTrue(e.path("healthcheck").path("test").toString().contains("/actuator/health/readiness"), "$s: readiness check")
            val deps = e.path("depends_on").propertyNames().toList()
            assertTrue(deps.isNotEmpty() && deps.all { it in allowedDeps }, "$s depends only on infrastructure: $deps")
            assertEquals(listOf("smss-internal"), e.path("networks").propertyNames().toList(), "$s: internal network only")
            assertEquals(s.replace('-', '_'), e.path("environment").path("DB_USER").asString())
        }
        val template = File(deploy, "templates/service.compose.yml").readText()
        assertTrue("<<: *service" in template && "build: ../services/__SERVICE__" in template)
    }

    @Test
    fun PC02_environmentProfilesExistForEachLowerEnvironmentAndReferenceOnlySyntheticOrAnonymisedSeeds() {
        val allowed = setOf("synthetic", "synthetic-anonymised", "anonymised-consented", "synthetic-production-sized")
        for (p in listOf("dev", "test", "uat", "preprod", "demo")) {
            val f = File(deploy, "profiles/$p.env")
            assertTrue(f.isFile, "profile $p")
            val vars = f.readLines().filter { '=' in it && !it.startsWith("#") }
                .associate { it.substringBefore('=') to it.substringAfter('=') }
            assertEquals(p, vars["SMSS_ENVIRONMENT"])
            assertTrue(vars["SMSS_DATA_SEED"] in allowed, "$p seed ${vars["SMSS_DATA_SEED"]} is synthetic or anonymised (§21.5)")
            val resolved = composeConfig("--env-file", f.path)
            assumeTrue(resolved != null, "docker compose CLI not available")
            assertEquals(vars["SMSS_DATA_SEED"], resolved!!.path("services").path("finance").path("environment").path("SMSS_DATA_SEED").asString())
        }
        assertFalse(File(deploy, "profiles/prod.env").exists(), "no production profile in this edition")
    }
}
