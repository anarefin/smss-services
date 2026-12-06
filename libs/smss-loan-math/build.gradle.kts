// smss-loan-math – Versioned calculation library (D-17): schedules, accrual, back-dated recalculation, DPD, classification/provisioning, EAR, payoff, capital/liquidity, with golden test vectors.
// Publish: ./gradlew :libs:smss-loan-math:publish  (to the Reposilite in deploy/docker-compose.yml)
// Public API, conventions and compatibility rules: libs/smss-loan-math/contracts/public-api.md, CHANGELOG.md.
// Golden vectors: libs/smss-loan-math/contracts/golden-vectors.json (schema golden-vectors.schema.json),
// shipped inside the jar and as separate files com.smss:smss-loan-math:<version>:golden-vectors@json (D-17).
plugins {
    id("smss.library")
}

// Semantic version (D-17). A breaking change to libs/smss-loan-math/contracts/public-api.txt needs a new MAJOR.
version = "0.11.0"

// D-32 (c), §24.1: 100 % branch coverage on calculation code, enforced by `check` on every build.
smssLibrary {
    requireFullBranchCoverage.set(true)
}

val loanMathVersion = version.toString()
val contractsDir = layout.projectDirectory.dir("contracts")
val bundleFile = contractsDir.file("golden-vectors.json")
val bundleSchemaFile = contractsDir.file("golden-vectors.schema.json")

// The artifact reports its own version at runtime (LoanMathInfo.version()) and carries the
// golden-vector bundle and its JSON Schema as classpath resources.
tasks.processResources {
    val v = loanMathVersion
    inputs.property("loanMathVersion", v)
    filesMatching("META-INF/smss-loan-math.properties") {
        expand(mapOf("version" to v))
    }
    from(contractsDir) {
        include("golden-vectors.json", "golden-vectors.schema.json")
        into("META-INF/smss-loan-math")
    }
}

// The bundle as its own downloadable artifact for dfa-mobile (D-17), versioned with the library:
// com.smss:smss-loan-math:<version>:golden-vectors@json and its schema :golden-vectors-schema@json.
// (Attached to the "maven" publication: a second publication in this script trips smss.library's
// PublishToMavenRepository rule, which reads `repository.name` before Gradle sets it; see
// contracts/CHANGE-REQUESTS.md.)
publishing {
    publications {
        named<MavenPublication>("maven") {
            artifact(bundleFile) {
                classifier = "golden-vectors"
                extension = "json"
            }
            artifact(bundleSchemaFile) {
                classifier = "golden-vectors-schema"
                extension = "json"
            }
        }
    }
}

// LM01: a throwaway Maven-layout repository holding the jar and POM that `publish` uploads, so the
// sample-consumer test resolves com.smss:smss-loan-math:<version> by coordinates.
val sampleRepo = layout.buildDirectory.dir("sample-consumer-repo")
val artifactPath = "com/smss/${project.name}/$loanMathVersion"
val assembleSampleRepo = tasks.register<Sync>("assembleSampleRepo") {
    description = "Lays out the published jar and POM as a file Maven repository for the LM01 sample consumer."
    val baseName = "${project.name}-$loanMathVersion"
    from(tasks.named("jar")) { into(artifactPath); rename { "$baseName.jar" } }
    from(tasks.named("generatePomFileForMavenPublication")) { into(artifactPath); rename { "$baseName.pom" } }
    from(bundleFile) { into(artifactPath); rename { "$baseName-golden-vectors.json" } }
    from(bundleSchemaFile) { into(artifactPath); rename { "$baseName-golden-vectors-schema.json" } }
    into(sampleRepo)
}

dependencies {
    // Tests only: JSON Schema validation of the bundle and the sample-consumer build.
    testImplementation(libs.json.schema.validator)
    testImplementation("tools.jackson.core:jackson-databind")
    testImplementation(gradleTestKit())
}

tasks.test {
    dependsOn(assembleSampleRepo)
    inputs.dir(contractsDir).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("contracts")
    inputs.file(layout.projectDirectory.file("CHANGELOG.md")).withPropertyName("changelog")
    inputs.dir(layout.projectDirectory.dir("src/main/java")).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("mainSources")
    systemProperty("smss.loanmath.version", loanMathVersion)
    systemProperty("smss.loanmath.contractsDir", contractsDir.asFile.absolutePath)
    systemProperty("smss.loanmath.changelog", layout.projectDirectory.file("CHANGELOG.md").asFile.absolutePath)
    systemProperty("smss.loanmath.mainSources", layout.projectDirectory.dir("src/main/java").asFile.absolutePath)
    systemProperty("smss.loanmath.sampleRepo", sampleRepo.get().asFile.absolutePath)
    // -PupdateApiBaseline=true rewrites libs/smss-loan-math/contracts/public-api.txt (additive changes only).
    systemProperty("smss.loanmath.updateApiBaseline", providers.gradleProperty("updateApiBaseline").getOrElse("false"))
}
