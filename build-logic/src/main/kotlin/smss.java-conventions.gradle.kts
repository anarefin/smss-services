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

// D-16 / D-17: per-service version catalogs (smss.service-catalogs) are visible to every module, so fail
// when a module's build script uses any catalog but its own (services/aml may use only smssAml).
run {
    fun catalogName(dir: String) = "smss" + dir.split('-').joinToString("") { it.replaceFirstChar(Char::uppercase) }
    val serviceCatalogs = layout.settingsDirectory.dir("services").asFile.listFiles().orEmpty()
        .filter { it.resolve("gradle/smss.versions.toml").isFile }
        .map { catalogName(it.name) }
        .toSet()
    val own = if (project.parent?.name == "services") catalogName(project.name) else null
    val script = buildFile.takeIf { it.isFile }?.readLines().orEmpty().joinToString("\n") { it.substringBefore("//") }
    val foreign = (serviceCatalogs - setOfNotNull(own)).filter { Regex("\\b$it\\b").containsMatchIn(script) }
    if (foreign.isNotEmpty()) {
        throw GradleException(
            "${project.path} uses the version catalog(s) ${foreign.sorted()} of another service (D-16, D-17): " +
                "pin smss-chassis / smss-loan-math only in this module's own gradle/smss.versions.toml" +
                (own?.let { " (catalog $it)" } ?: "") + ".",
        )
    }
}

// D-15: OpenAPI 3.1 / JSON Schema lint of this package's contracts/<module-name>/ folder, if any.
registerContractsLint(layout.settingsDirectory.dir("contracts/${project.name}"))
