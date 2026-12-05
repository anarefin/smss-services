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
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("io.micrometer:micrometer-registry-prometheus")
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

// D-32(c): >= 90 % line coverage on the `service` package.
// Off by default while services are skeletons; enable per service with -PenforceCoverage=true
// (or flip the default once business code lands).
val enforceCoverage = providers.gradleProperty("enforceCoverage").map { it.toBoolean() }.getOrElse(false)

tasks.named<JacocoReport>("jacocoTestReport") {
    dependsOn(tasks.named("test"))
}

tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
    dependsOn(tasks.named("test"))
    enabled = enforceCoverage
    violationRules {
        rule {
            element = "PACKAGE"
            includes = listOf("com.smss.*.service")
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.90".toBigDecimal()
            }
        }
    }
}

tasks.named("check") { dependsOn(tasks.named("jacocoTestCoverageVerification")) }
