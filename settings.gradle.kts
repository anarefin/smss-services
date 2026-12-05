// SMSS monorepo root (platform-compose, D-15).
// Every package is its own module; services never depend on each other or on libs via project(...) (D-16).
rootProject.name = "smss-services"

pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        // Local Reposilite in the Compose stack hosts smss-chassis / smss-loan-math (D-14, D-16).
        maven {
            name = "smss"
            url = uri(providers.gradleProperty("smssRepoUrl").getOrElse("http://localhost:8084/releases"))
            isAllowInsecureProtocol = true
            content { includeGroup("com.smss") }
        }
        maven {
            name = "smssSnapshots"
            url = uri(providers.gradleProperty("smssSnapshotRepoUrl").getOrElse("http://localhost:8084/snapshots"))
            isAllowInsecureProtocol = true
            content { includeGroup("com.smss") }
        }
        mavenLocal { content { includeGroup("com.smss") } }
    }
}

// Libraries (published artifacts, Wave 0)
include(":libs:smss-chassis", ":libs:smss-loan-math")

// Backend services - one Spring Boot app each
listOf(
    "aml", "audit", "cdc-relay", "collections", "compliance-reporting", "customer-origination",
    "documents", "exceptions-recon", "finance", "institution-iam", "integration-hub", "loan-servicing",
    "migration-service", "notifications", "payment-tracker", "provider-sim", "rule-engine", "sector-reports",
).forEach { include(":services:$it") }

// Acceptance suite (D-19)
include(":tests:e2e")
