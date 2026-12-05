package com.smss.buildlogic

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/** platform-compose#01, AC 1: every package is its own module; no project(...) dependencies (D-16). */
class RootBuildTest {

    /** Package directories from the root CLAUDE.md package table (the source of truth for packages). */
    private fun packageDirs(): Set<String> =
        File(repoRoot, "CLAUDE.md").readLines()
            .mapNotNull { Regex("""^\| `([^`]+)/` \|""").find(it)?.groupValues?.get(1) }
            .filter { it != "deploy" } // platform-compose is the root build itself
            .toSet()

    /** Module directories declared in settings.gradle.kts (the `smssModules` list). */
    private fun settingsModules(): Set<String> {
        val settings = File(repoRoot, "settings.gradle.kts").readText()
        val block = Regex("""val smssModules = listOf\((.*?)\n\)""", RegexOption.DOT_MATCHES_ALL).find(settings)
            ?: error("settings.gradle.kts must declare `val smssModules = listOf(...)`")
        return Regex("\"([^\"]+)\"").findAll(block.groupValues[1].lines().joinToString("\n") { it.substringBefore("//") }).map { it.groupValues[1] }.toSet()
    }

    @Test
    fun PC01_rootBuildListsEveryPackageFromRootPackageTableAsItsOwnModule() {
        val packages = packageDirs()
        assertTrue(packages.size >= 23, "package table parsed: $packages")
        assertEquals(packages.sorted(), settingsModules().sorted())
    }

    @Test
    fun PC01_projectDependencyBetweenModulesFailsTheBuild() {
        val fx = Fixture()
            .module("libs/demo-lib", "plugins { id(\"smss.library\") }\nversion = \"1.0.0\"")
            .module(
                "services/demo",
                """
                plugins { id("smss.spring-service") }
                dependencies { implementation(project(":libs:demo-lib")) }
                """,
            )
        val result = fx.fail(":services:demo:compileJava")
        assertTrue(result.output.contains("D-16"), result.output.takeLast(2000))
    }
}
