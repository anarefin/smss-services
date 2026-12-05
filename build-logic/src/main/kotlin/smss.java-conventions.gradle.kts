// Base Java conventions for every SMSS JVM module (D-15).
// Not allowed here or anywhere: Lombok, Spring Modulith, ArchUnit, jOOQ (D-27 to D-32).
import com.smss.buildlogic.registerContractsLint

plugins {
    java
}

val libs = the<VersionCatalogsExtension>().named("libs")

group = "com.smss"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(libs.findVersion("java").get().requiredVersion))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all,-processing,-serial"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// D-16: no module may depend on another module through project(...); use published coordinates.
configurations.configureEach {
    val configurationName = name
    dependencies.withType<ProjectDependency>().configureEach {
        throw GradleException(
            "Project dependency on '$path' in configuration '$configurationName' of ${project.path} is not allowed (D-16): " +
                "depend on the published artifact by coordinates, for example com.smss:smss-chassis:<version>.",
        )
    }
}

// D-15: OpenAPI 3.1 / JSON Schema lint of this package's contracts/<module-name>/ folder, if any.
registerContractsLint(layout.settingsDirectory.dir("contracts/${project.name}"))
