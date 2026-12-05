// Convention plugin for versioned SMSS libraries (smss-chassis, smss-loan-math), D-16 / D-17.
// Published to the Compose Reposilite; services consume them by coordinates + version only.
plugins {
    id("smss.java-conventions")
    `java-library`
    `maven-publish`
    jacoco
}

java {
    withSourcesJar()
}

// D-32: switchable 100 % branch gate (smss-loan-math: smssLibrary { requireFullBranchCoverage.set(true) }).
val smssLibrary = extensions.create<com.smss.buildlogic.SmssLibraryExtension>("smssLibrary")
smssLibrary.requireFullBranchCoverage.convention(false)

tasks.named<JacocoReport>("jacocoTestReport") {
    dependsOn(tasks.named("test"))
}

tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
    dependsOn(tasks.named("test"))
    val gate = smssLibrary.requireFullBranchCoverage
    onlyIf("smssLibrary.requireFullBranchCoverage is true") { gate.get() }
    violationRules {
        rule {
            element = "BUNDLE"
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = "1.0".toBigDecimal()
            }
        }
    }
}

tasks.named("check") { dependsOn(tasks.named("jacocoTestCoverageVerification")) }

// Semantic versions only: MAJOR.MINOR.PATCH with optional -SNAPSHOT / -rc.N pre-release (D-16).
val semver = Regex("""^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(-[0-9A-Za-z.-]+)?$""")
val verifySemanticVersion = tasks.register("verifySemanticVersion") {
    group = "verification"
    description = "Fails unless the library version is a semantic version."
    val v = project.version.toString()
    doLast {
        if (!semver.matches(v)) {
            throw GradleException("Library version '$v' is not a semantic version (MAJOR.MINOR.PATCH[-pre]).")
        }
    }
}

// Two Reposilite repositories; each publish goes to exactly one, chosen by the -SNAPSHOT suffix.
// Credentials (smssRepoUser / smssRepoPassword) live in ~/.gradle/gradle.properties, never in git.
fun org.gradle.api.artifacts.repositories.MavenArtifactRepository.smssRepo(repoName: String, urlProperty: String, default: String) {
    name = repoName
    url = uri(providers.gradleProperty(urlProperty).getOrElse(default))
    isAllowInsecureProtocol = true
    if (url.scheme == "http" || url.scheme == "https") {
        credentials {
            username = providers.gradleProperty("smssRepoUser").orNull
            password = providers.gradleProperty("smssRepoPassword").orNull
        }
    }
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
        }
    }
    repositories {
        maven { smssRepo("smss", "smssRepoUrl", "http://localhost:8084/releases") }
        maven { smssRepo("smssSnapshots", "smssSnapshotRepoUrl", "http://localhost:8084/snapshots") }
    }
}

// A module may add its own publications (e.g. smss-loan-math's golden-vector bundle as a separate
// artifact, CHANGE-REQUESTS #2); they follow the same rule. maven-publish sets `repository` only after
// this action has run, so it is read when the task is about to execute, never while it is configured.
tasks.withType<PublishToMavenRepository>().configureEach {
    dependsOn(verifySemanticVersion)
    val snapshot = project.version.toString().endsWith("-SNAPSHOT")
    onlyIf("release goes to smss, snapshot to smssSnapshots") { task ->
        ((task as PublishToMavenRepository).repository.name == "smssSnapshots") == snapshot
    }
}

dependencies {
    // Test-only BOM (keeps the published POM free of Spring Boot management)
    testImplementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
