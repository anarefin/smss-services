// smss-chassis – Versioned chassis libraries (D-16): tenant context + RLS, outbox/inbox, idempotency, problem+json, Money, clock, field encryption/masking, event envelope, audit outbox, exception events, usage reporting, service-to-service JWT.
// Publish: ./gradlew :libs:smss-chassis:publish  (to the Reposilite in deploy/docker-compose.yml)
// Public API, stability levels and upgrade rules: contracts/smss-chassis/public-api.md, CHANGELOG.md.
plugins {
    id("smss.library")
}

// Semantic version (D-16). A breaking change to contracts/smss-chassis/public-api.txt needs a new MAJOR.
version = "0.1.0"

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

val contractsDir = layout.settingsDirectory.dir("contracts/smss-chassis")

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

    // Tests only: JSON Schema validation of the published contracts and the sample-consumer build.
    testImplementation(libs.json.schema.validator)
    testImplementation("tools.jackson.core:jackson-databind")
    testImplementation(gradleTestKit())

    // smss-chassis#07: Money through Hibernate into a real PostgreSQL NUMERIC(18,2) column.
    testImplementation("jakarta.persistence:jakarta.persistence-api")
    testImplementation("org.hibernate.orm:hibernate-core")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testRuntimeOnly("org.postgresql:postgresql")
}

tasks.test {
    dependsOn(assembleSampleRepo)
    inputs.dir(contractsDir).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("contracts")
    inputs.file(layout.projectDirectory.file("CHANGELOG.md")).withPropertyName("changelog")
    systemProperty("smss.chassis.version", chassisVersion)
    systemProperty("smss.chassis.contractsDir", contractsDir.asFile.absolutePath)
    systemProperty("smss.chassis.changelog", layout.projectDirectory.file("CHANGELOG.md").asFile.absolutePath)
    systemProperty("smss.chassis.sampleRepo", sampleRepo.get().asFile.absolutePath)
    // -PupdateApiBaseline=true rewrites contracts/smss-chassis/public-api.txt (additive changes only).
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
