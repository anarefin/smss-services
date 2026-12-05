// qa-e2e (D-19): acceptance suites A–D, restructure, month-end, onboarding, isolation.
// No service code. Drives the full Compose stack via public APIs and provider-sim triggers.
// Excluded from the default `test` task; run with ./gradlew :tests:e2e:e2eTest once the stack is up.
plugins {
    id("smss.java-conventions")
}

dependencies {
    testImplementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.named<Test>("test") { enabled = false }

tasks.register<Test>("e2eTest") {
    description = "Runs end-to-end suites against a running docker compose stack."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnitPlatform()
    systemProperty("smss.gatewayUrl", providers.gradleProperty("smssGatewayUrl").getOrElse("http://localhost:9080"))
}
