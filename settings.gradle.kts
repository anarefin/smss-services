// SMSS monorepo root (platform-compose, D-15).
// Every package in the root CLAUDE.md package table is its own module (deploy/ is this root build).
// Modules never depend on each other through project(...): shared code arrives only as versioned
// artifacts from Reposilite (D-16, D-17). smss.java-conventions fails the build on a project dependency.
rootProject.name = "smss-services"

pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

// Per-service version catalogs (D-16, D-17): services/<name>/gradle/smss.versions.toml, copied from
// gradle/templates/service.versions.toml, becomes catalog `smss<Name>` (for example smssAml).
plugins {
    id("smss.service-catalogs")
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

// One entry per package directory from the root CLAUDE.md package table (checked by build-logic tests),
// except apps/dfa-android: the DFA is a separate Android Gradle build (D-15), built on its own.
val smssModules = listOf(
    // Libraries (published artifacts)
    "libs/smss-chassis", "libs/smss-loan-math",
    // Backend services: one Spring Boot app each
    "services/aml", "services/audit", "services/cdc-relay", "services/collections",
    "services/compliance-reporting", "services/customer-origination", "services/documents",
    "services/exceptions-recon", "services/finance", "services/institution-iam", "services/integration-hub",
    "services/loan-servicing", "services/migration-service", "services/notifications",
    "services/payment-tracker", "services/provider-sim", "services/rule-engine", "services/sector-reports",
    // Channels (each owner adds its own build script); apps/dfa-android is its own Android build (D-15)
    "apps/web-workspace",
    // Acceptance suite (D-19)
    "tests/e2e",
)
smssModules.forEach { include(":" + it.replace('/', ':')) }
