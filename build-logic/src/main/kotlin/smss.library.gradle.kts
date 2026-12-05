// Convention plugin for versioned SMSS libraries (smss-chassis, smss-loan-math), D-16 / D-17.
// Published to the Compose Reposilite; services consume them by coordinates + version only.
plugins {
    id("smss.java-conventions")
    `java-library`
    `maven-publish`
}

java {
    withSourcesJar()
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
        }
    }
    repositories {
        maven {
            name = "smss"
            val releases = providers.gradleProperty("smssRepoUrl").getOrElse("http://localhost:8084/releases")
            val snapshots = providers.gradleProperty("smssSnapshotRepoUrl").getOrElse("http://localhost:8084/snapshots")
            url = uri(if (version.toString().endsWith("SNAPSHOT")) snapshots else releases)
            isAllowInsecureProtocol = true
            credentials {
                username = providers.gradleProperty("smssRepoUser").orNull
                password = providers.gradleProperty("smssRepoPassword").orNull
            }
        }
    }
}

dependencies {
    // Test-only BOM (keeps the published POM free of Spring Boot management)
    testImplementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
