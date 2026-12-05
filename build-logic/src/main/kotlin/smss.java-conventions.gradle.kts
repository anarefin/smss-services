// Base Java conventions for every SMSS JVM module (D-15).
// Not allowed here or anywhere: Lombok, Spring Modulith, ArchUnit, jOOQ (D-27 to D-32).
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
