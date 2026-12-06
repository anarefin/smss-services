// smss-chassis – Versioned chassis libraries (D-16): tenant context + RLS, outbox/inbox, idempotency, problem+json, Money, clock, field encryption/masking, event envelope, audit outbox, exception events, usage reporting, service-to-service JWT.
// Publish: ./gradlew :libs:smss-chassis:publish  (to the Reposilite in deploy/docker-compose.yml)
// Public API, stability levels and upgrade rules: libs/smss-chassis/contracts/public-api.md, CHANGELOG.md.
plugins {
    id("smss.library")
}

// RLS test harness for services (FR-PLT-011/012), published as the "test-fixtures" feature variant
// (capability com.smss:smss-chassis-test-fixtures): consume it with
// testImplementation(testFixtures("com.smss:smss-chassis:<version>")) next to the main artifact.
// Declared by hand rather than with `java-test-fixtures`, which adds a project(...) self-dependency
// that the D-16 guard in smss.java-conventions refuses.
val testFixtures: SourceSet = sourceSets.create("testFixtures") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
java {
    registerFeature("testFixtures") {
        usingSourceSet(testFixtures)
        withSourcesJar()
    }
}
sourceSets.test {
    compileClasspath += testFixtures.output
    runtimeClasspath += testFixtures.output
}
configurations.named("testImplementation") { extendsFrom(configurations["testFixturesApi"]) }

// Semantic version (D-16). A breaking change to libs/smss-chassis/contracts/public-api.txt needs a new MAJOR.
version = "0.3.1"

val chassisVersion = version.toString()

// The artifact reports its own version at runtime (ChassisInfo.version()).
tasks.processResources {
    val v = chassisVersion
    inputs.property("chassisVersion", v)
    filesMatching("META-INF/smss-chassis.properties") {
        expand(mapOf("version" to v))
    }
}

// CH01: a throwaway Maven-layout repository holding exactly the jar and POM that `publish` uploads,
// so the sample-consumer test resolves com.smss:smss-chassis:<version> by coordinates.
// (Assembled with Sync: an extra publishing repository declared here trips smss.library's
// PublishToMavenRepository rule, which reads `repository.name` before Gradle sets it.)
val sampleRepo = layout.buildDirectory.dir("sample-consumer-repo")
val artifactPath = "com/smss/${project.name}/$chassisVersion"
val assembleSampleRepo = tasks.register<Sync>("assembleSampleRepo") {
    description = "Lays out the published jar and POM as a file Maven repository for the CH01 sample consumer."
    val baseName = "${project.name}-$chassisVersion"
    from(tasks.named("jar")) { into(artifactPath); rename { "$baseName.jar" } }
    from(tasks.named("generatePomFileForMavenPublication")) { into(artifactPath); rename { "$baseName.pom" } }
    into(sampleRepo)
}

val contractsDir = layout.projectDirectory.dir("contracts")

// Tests validate sample events against the published schemas from the test classpath (no network).
val contractTestResources = tasks.register<Sync>("contractTestResources") {
    from(contractsDir) { into("contracts/smss-chassis") }
    into(layout.buildDirectory.dir("contract-test-resources"))
}
sourceSets.test { resources.srcDir(contractTestResources) }

dependencies {
    // smss-chassis#03: Spring MVC / Jackson 3 web support. compileOnly keeps the published POM free of
    // runtime dependencies: every consumer is a Spring Boot service (smss.spring-service) that already
    // has spring-webmvc, spring-tx, jakarta.validation, the servlet API and Jackson 3 on its classpath.
    val springBootBom = platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES)
    compileOnly(springBootBom)
    compileOnly("org.springframework:spring-webmvc")
    compileOnly("org.springframework:spring-tx")
    // smss-chassis#04: the outbox publisher joins the caller's transaction through spring-jdbc
    // (DataSourceUtils / JdbcTemplate); every service has it through spring-boot-starter-data-jpa.
    compileOnly("org.springframework:spring-jdbc")
    compileOnly("jakarta.servlet:jakarta.servlet-api")
    compileOnly("jakarta.validation:jakarta.validation-api")
    compileOnly("tools.jackson.core:jackson-databind")
    // smss-chassis#07: JPA AttributeConverter for Money (services have jakarta.persistence via data-jpa).
    compileOnly("jakarta.persistence:jakarta.persistence-api")

    testImplementation("org.springframework:spring-webmvc")
    testImplementation("org.springframework:spring-tx")
    testImplementation("org.springframework:spring-test")
    testImplementation("jakarta.servlet:jakarta.servlet-api")
    testImplementation("org.hibernate.validator:hibernate-validator")
    testImplementation("org.apache.tomcat.embed:tomcat-embed-el")
    testImplementation("com.jayway.jsonpath:json-path")
    testImplementation("org.hamcrest:hamcrest")
    testImplementation("org.skyscreamer:jsonassert")

    // Test fixtures (RLS harness): explicit versions, the Boot BOM is test-only in smss.library.
    // Kept equal to the Spring Boot 4.2.0 BOM (testcontainers 2.0.5, postgresql 42.7.14).
    "testFixturesApi"("org.testcontainers:testcontainers-postgresql:2.0.5")
    "testFixturesApi"("org.postgresql:postgresql:42.7.14")
    // OutboxTestSupport (smss-chassis#04): producers validate outbox rows against their published
    // JSON Schemas; brings Jackson 3 (tools.jackson) with it.
    "testFixturesApi"(libs.json.schema.validator)

    // Tests only: prove tenant scoping through real JdbcTemplate and Hibernate (JPA) on PostgreSQL.
    testImplementation("org.springframework:spring-jdbc")
    testImplementation("org.hibernate.orm:hibernate-core")

    // Tests only: JSON Schema validation of the published contracts and the sample-consumer build.
    testImplementation(libs.json.schema.validator)
    testImplementation("tools.jackson.core:jackson-databind")
    testImplementation(gradleTestKit())

    // smss-chassis#07: Money through Hibernate (above) into NUMERIC(18,2) on the shared RLS harness container.
    testImplementation("jakarta.persistence:jakarta.persistence-api")

    // smss-chassis#08 (D-14): service-to-service JWT. Spring Security resource server + SLF4J MDC come from
    // the service (spring-boot-starter-oauth2-resource-server, spring-boot-starter-logging).
    val security = listOf(
        "org.springframework.security:spring-security-config",
        "org.springframework.security:spring-security-web",
        "org.springframework.security:spring-security-oauth2-resource-server",
        "org.springframework.security:spring-security-oauth2-jose",
        "org.slf4j:slf4j-api",
    )
    security.forEach { compileOnly(it); testImplementation(it) }
    testImplementation("ch.qos.logback:logback-classic")

    // smss-chassis#16 (D-24, D-32 d): Temporal workers and workflow conventions. compileOnly keeps the
    // POM free of runtime dependencies: a workflow service adds io.temporal:temporal-sdk itself (same
    // version, see CHANGELOG). The test kit (test fixtures) brings the in-process time-skipping test
    // server with io.temporal:temporal-testing.
    val temporalVersion = "1.41.1"
    compileOnly("io.temporal:temporal-sdk:$temporalVersion")
    "testFixturesApi"("io.temporal:temporal-sdk:$temporalVersion")
    "testFixturesApi"("io.temporal:temporal-testing:$temporalVersion")
}

tasks.test {
    dependsOn(assembleSampleRepo)
    inputs.dir(contractsDir).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("contracts")
    inputs.file(layout.projectDirectory.file("CHANGELOG.md")).withPropertyName("changelog")
    systemProperty("smss.chassis.version", chassisVersion)
    systemProperty("smss.chassis.contractsDir", contractsDir.asFile.absolutePath)
    systemProperty("smss.chassis.changelog", layout.projectDirectory.file("CHANGELOG.md").asFile.absolutePath)
    systemProperty("smss.chassis.sampleRepo", sampleRepo.get().asFile.absolutePath)
    // smss-chassis#08: the Keycloak Testcontainer imports the Compose realm (owned by platform-compose, read only).
    val keycloakRealm = layout.settingsDirectory.file("deploy/keycloak/import/smss-realm.json")
    inputs.file(keycloakRealm).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("keycloakRealm")
    systemProperty("smss.chassis.keycloakRealm", keycloakRealm.asFile.absolutePath)
    // smss-chassis#13: the Vault Testcontainer is loaded by the Compose bootstrap (owned by platform-compose, read only).
    val vaultBootstrap = layout.settingsDirectory.file("deploy/vault/bootstrap.sh")
    inputs.file(vaultBootstrap).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("vaultBootstrap")
    systemProperty("smss.chassis.vaultBootstrap", vaultBootstrap.asFile.absolutePath)
    // gradleTestKit() also brings an SLF4J provider; log assertions (#08) need Logback, as in a service.
    systemProperty("slf4j.provider", "ch.qos.logback.classic.spi.LogbackServiceProvider")
    // -PupdateApiBaseline=true rewrites libs/smss-chassis/contracts/public-api.txt (additive changes only).
    systemProperty("smss.chassis.updateApiBaseline", providers.gradleProperty("updateApiBaseline").getOrElse("false"))
}

// smss-chassis#07 AC 5: 100 % branch (and line) coverage on the money package, always enforced.
val moneyCoverage = tasks.register<JacocoCoverageVerification>("moneyCoverageVerification") {
    description = "Fails unless com.smss.chassis.money has 100 % branch and line coverage."
    group = "verification"
    dependsOn(tasks.test)
    executionData(tasks.test.map { t -> t.extensions.getByType<JacocoTaskExtension>().destinationFile!! })
    sourceDirectories.from(sourceSets.main.map { it.allJava.srcDirs })
    classDirectories.from(sourceSets.main.map { m -> m.output.classesDirs.asFileTree.matching { include("com/smss/chassis/money/**") } })
    violationRules {
        rule {
            element = "BUNDLE"
            limit { counter = "BRANCH"; value = "COVEREDRATIO"; minimum = "1.0".toBigDecimal() }
            limit { counter = "LINE"; value = "COVEREDRATIO"; minimum = "1.0".toBigDecimal() }
        }
    }
}
tasks.check { dependsOn(moneyCoverage) }
