package com.smss.buildlogic

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import java.io.File
import java.nio.file.Files

/** Repository root of the real SMSS checkout (set by build-logic/build.gradle.kts). */
val repoRoot: File = File(System.getProperty("smss.repoRoot")).canonicalFile

/**
 * A throwaway Gradle build that applies the SMSS convention plugins under test, with the real
 * version catalog. Modules are added with [module]; files with [file].
 */
class Fixture(val dir: File = Files.createTempDirectory("smss-fixture").toFile()) {
    private val modules = mutableListOf<String>()
    var extraRepos: String = ""
    var settingsPlugins: String = ""

    fun file(path: String, content: String): File =
        File(dir, path).apply { parentFile.mkdirs(); writeText(content.trimIndent() + "\n") }

    fun module(path: String, buildScript: String): Fixture {
        modules += path
        file("$path/build.gradle.kts", buildScript)
        return this
    }

    private fun writeSettings() {
        File(dir, "gradle").mkdirs()
        File(repoRoot, "gradle/libs.versions.toml").copyTo(File(dir, "gradle/libs.versions.toml"), overwrite = true)
        file(
            "settings.gradle.kts",
            """
            plugins { $settingsPlugins }
            rootProject.name = "fixture"
            dependencyResolutionManagement {
                repositories {
                    $extraRepos
                    mavenCentral()
                }
            }
            ${modules.joinToString("\n") { "include(\":" + it.replace('/', ':') + "\")" }}
            """,
        )
        if (!File(dir, "gradle.properties").exists()) {
            file("gradle.properties", "org.gradle.configuration-cache=true\norg.gradle.jvmargs=-Xmx512m")
        }
    }

    fun runner(vararg args: String): GradleRunner {
        writeSettings()
        return GradleRunner.create()
            .withProjectDir(dir)
            .withPluginClasspath()
            .withArguments(*args, "--stacktrace")
            .forwardOutput()
    }

    fun build(vararg args: String): BuildResult = runner(*args).build()
    fun fail(vararg args: String): BuildResult = runner(*args).buildAndFail()
}
