// Root build (platform-compose, D-15). Module conventions live in build-logic/.
// `./gradlew build` from a clean checkout builds every module, lints every contracts/<package>/
// folder (OpenAPI 3.1, JSON Schema) and runs the convention-plugin tests of build-logic.
plugins {
    id("smss.root")
}

tasks.named("check") {
    dependsOn(gradle.includedBuild("build-logic").task(":check"))
}
