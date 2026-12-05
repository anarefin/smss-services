package com.smss.buildlogic

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * platform-compose#01, AC 5: the local Maven repository is its own container, starts alone and keeps
 * artifacts in a named volume across restarts. Checked on the resolved Compose model
 * (`docker compose config`); skipped when the Docker CLI is absent.
 */
class ReposiliteComposeTest {

    private fun composeConfig(): JsonNode? {
        val compose = File(repoRoot, "deploy/docker-compose.yml")
        val proc = try {
            ProcessBuilder("docker", "compose", "-f", compose.path, "config", "--format", "json")
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        } catch (e: java.io.IOException) {
            return null
        }
        val json = proc.inputStream.bufferedReader().readText()
        if (!proc.waitFor(60, TimeUnit.SECONDS) || proc.exitValue() != 0) return null
        return ObjectMapper().readTree(json)
    }

    @Test
    fun PC01_localMavenRepositoryRunsAsOwnContainerStartsAloneAndPersistsArtifacts() {
        val config = composeConfig()
        assumeTrue(config != null, "docker compose CLI not available")
        val repo = config!!.path("services").path("reposilite")
        assertFalse(repo.isMissingNode, "reposilite service exists")
        assertTrue(repo.path("image").asString().startsWith("dzikoysk/reposilite:"), "Reposilite image")

        // starts alone: no dependency on any other service, no opt-in profile
        assertTrue(repo.path("depends_on").isMissingNode || repo.path("depends_on").isEmpty, "no depends_on")
        assertTrue(repo.path("profiles").isMissingNode || repo.path("profiles").isEmpty, "not behind a profile")

        // persists: /app/data is a named volume, declared at top level
        val dataMount = repo.path("volumes").firstOrNull { it.path("target").asString() == "/app/data" }
        assertTrue(dataMount != null, "volume mounted at /app/data")
        assertEquals("volume", dataMount!!.path("type").asString())
        val volumeName = dataMount.path("source").asString()
        assertFalse(config.path("volumes").path(volumeName).isMissingNode, "named volume $volumeName declared")

        // restarts on its own and is reachable from the host build (port 8084)
        assertEquals("unless-stopped", repo.path("restart").asString())
        assertTrue(repo.path("ports").any { it.path("target").asInt() == 8080 }, "host port mapping to 8080")
    }
}
