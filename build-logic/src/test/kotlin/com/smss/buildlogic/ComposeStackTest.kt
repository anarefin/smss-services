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
    private val oneShots = listOf("credentials-init", "vault-bootstrap", "objectstore-bootstrap", "apisix-routes")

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
