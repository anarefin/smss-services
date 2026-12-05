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
    // Tests only: JSON Schema validation of the published contracts and the sample-consumer build.
    testImplementation(libs.json.schema.validator)
    testImplementation("tools.jackson.core:jackson-databind")
    testImplementation(gradleTestKit())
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
