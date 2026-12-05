// Convention plugin for every SMSS Spring Boot service (D-15, D-27 to D-32).
// Applies Spring Boot, Spring Data JPA, Flyway, MapStruct, actuator/Prometheus and the coverage gate
// on the `service` package. Each service still pins smss-chassis / smss-loan-math itself (D-16, D-17).
import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    id("smss.java-conventions")
    id("org.springframework.boot")
    jacoco
}

val libs = the<VersionCatalogsExtension>().named("libs")
fun lib(alias: String) = libs.findLibrary(alias).get()

dependencies {
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    annotationProcessor(platform(SpringBootPlugin.BOM_COORDINATES))
    testImplementation(platform(SpringBootPlugin.BOM_COORDINATES))

    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    // D-14 (CHANGE-REQUESTS #3): every service checks the caller's Keycloak client-credentials JWT with the
    // Spring Security resource server (+ jose); smss-chassis ServiceSecurity / ServiceRestClients build on it.
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("io.micrometer:micrometer-registry-prometheus")
    // NFR-OPS-001 (platform-compose#04): Micrometer Tracing over OpenTelemetry, OTLP export to the collector;
    // puts traceId/spanId in the MDC for the log pattern. Endpoint and sampling come from the x-service env.
    implementation("org.springframework.boot:spring-boot-starter-opentelemetry")
    runtimeOnly("org.postgresql:postgresql")

    implementation(lib("mapstruct"))
    annotationProcessor(lib("mapstruct-processor"))

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Stable jar name so each Dockerfile can COPY build/libs/app.jar
tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
    archiveFileName.set("app.jar")
}
tasks.named<Jar>("jar") { enabled = false }

// Container image build from the service's own Dockerfile (D-14, D-15). Same tag Compose uses
// (deploy/docker-compose.yml: smss/<service>:dev). Not part of `build`: run ./gradlew :services:<n>:dockerImage.
val imageTag = providers.gradleProperty("smssImageTag").getOrElse("dev")
val dockerfile = layout.projectDirectory.file("Dockerfile")
tasks.register<Exec>("dockerImage") {
    group = "build"
    description = "Builds the container image smss/${project.name}:$imageTag from this service's Dockerfile."
    dependsOn(tasks.named("bootJar"))
    inputs.file(dockerfile).optional()
    val hasDockerfile = dockerfile.asFile.exists()
    onlyIf("service has a Dockerfile") { hasDockerfile }
    workingDir = layout.projectDirectory.asFile
    commandLine("docker", "build", "-t", "smss/${project.name}:$imageTag", "-f", "Dockerfile", ".")
}

// D-32(c): >= 90 % line coverage on the `service` package and its subpackages; `check` (and so `build`) fails below it.
// A skeleton without a `service` package has nothing to measure and passes.
// Local escape hatch only (never in CI): -PenforceCoverage=false
val enforceCoverage = providers.gradleProperty("enforceCoverage").map { it.toBoolean() }.getOrElse(true)

tasks.named<JacocoReport>("jacocoTestReport") {
    dependsOn(tasks.named("test"))
}

tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
    dependsOn(tasks.named("test"))
    enabled = enforceCoverage
    violationRules {
        rule {
            element = "PACKAGE"
            includes = listOf("com.smss.*.service", "com.smss.*.service.*")
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.90".toBigDecimal()
            }
        }
    }
}

tasks.named("check") { dependsOn(tasks.named("jacocoTestCoverageVerification")) }

// Prometheus exemplars off in service tests (Compose does the same via the x-service env): with OpenTelemetry
// tracing, Boot's lazy exemplar SpanContext resolves the Tracer from the JVM GC notification thread during
// context startup and can deadlock the bean factory, hanging the test JVM. Nothing in the spec needs exemplars.
tasks.withType<Test>().configureEach {
    systemProperty("management.tracing.exemplars.include", "none")
}
