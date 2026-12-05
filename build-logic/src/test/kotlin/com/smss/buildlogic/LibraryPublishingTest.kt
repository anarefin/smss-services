package com.smss.buildlogic

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files

/** platform-compose#01, AC 4: libraries publish semver artifacts; consumers resolve by coordinates (D-16). */
class LibraryPublishingTest {

    private val repo: File = Files.createTempDirectory("smss-repo").toFile()

    private fun library(version: String) = Fixture().apply {
        module("libs/demo-lib", "plugins { id(\"smss.library\") }\nversion = \"$version\"")
        file(
            "libs/demo-lib/src/main/java/com/smss/demo/Greeting.java",
            """
            package com.smss.demo;
            public final class Greeting { public static String hello() { return "hello"; } }
            """,
        )
    }

    @Test
    fun PC01_libraryPublishesVersionAndSampleConsumerResolvesByCoordinatesOnly() {
        val repoUrl = repo.toURI().toString()
        library("1.2.3").build(":libs:demo-lib:publish", "-PsmssRepoUrl=$repoUrl")
        assertTrue(File(repo, "com/smss/demo-lib/1.2.3/demo-lib-1.2.3.jar").isFile, "artifact in repository")
        assertTrue(File(repo, "com/smss/demo-lib/1.2.3/demo-lib-1.2.3.pom").isFile, "pom in repository")

        // A separate build that knows the library only by group:artifact:version.
        val consumer = Fixture().apply {
            extraRepos = "maven { url = uri(\"$repoUrl\"); content { includeGroup(\"com.smss\") } }"
            module(
                "services/consumer",
                """
                plugins { id("smss.java-conventions") }
                dependencies { implementation("com.smss:demo-lib:1.2.3") }
                """,
            )
            file(
                "services/consumer/src/main/java/com/smss/consumer/Uses.java",
                """
                package com.smss.consumer;
                public final class Uses { public String v() { return com.smss.demo.Greeting.hello(); } }
                """,
            )
        }
        consumer.build(":services:consumer:compileJava")
    }

    @Test
    fun CR2_libraryModuleAddsItsOwnPublicationAndBothGoToTheRepository() {
        // e.g. smss-loan-math's golden-vector bundle published as its own module (D-17)
        val fx = Fixture().module(
            "libs/demo-lib",
            """
            plugins { id("smss.library") }
            version = "1.2.3"
            publishing {
                publications {
                    create<MavenPublication>("goldenVectors") {
                        artifactId = "demo-lib-golden-vectors"
                        artifact(layout.projectDirectory.file("vectors/bundle.json")) { extension = "json" }
                    }
                }
            }
            """,
        )
        fx.file("libs/demo-lib/vectors/bundle.json", """{"vectors":[]}""")
        val repoUrl = repo.toURI().toString()
        fx.build(":libs:demo-lib:publish", "-PsmssRepoUrl=$repoUrl")
        assertTrue(File(repo, "com/smss/demo-lib/1.2.3/demo-lib-1.2.3.jar").isFile, "main artifact")
        assertTrue(
            File(repo, "com/smss/demo-lib-golden-vectors/1.2.3/demo-lib-golden-vectors-1.2.3.json").isFile,
            "extra publication as a separate artifact",
        )
    }

    @Test
    fun PC01_libraryRefusesToPublishNonSemanticVersion() {
        val result = library("1.2").fail(":libs:demo-lib:publish", "-PsmssRepoUrl=${repo.toURI()}")
        assertTrue(result.output.contains("semantic version"), result.output.takeLast(1500))
    }
}
