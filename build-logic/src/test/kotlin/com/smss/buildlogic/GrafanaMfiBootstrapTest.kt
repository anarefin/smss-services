package com.smss.buildlogic

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit

/**
 * platform-compose#04 (NFR-OPS-001, "an MFI-scoped viewer cannot select another MFI"): deploy/grafana/bootstrap.sh
 * must fail closed when it cannot prove an MFI viewer is outside the platform organisation (org 1, which sees every
 * MFI's series). Runs the real script with sh + curl against a fake Grafana Admin API.
 */
class GrafanaMfiBootstrapTest {

    private val deploy = File(repoRoot, "deploy")
    private var server: HttpServer? = null
    private val calls = mutableListOf<String>()

    @AfterEach
    fun stop() { server?.stop(0) }

    /** Fake Grafana: one MFI org (id 2), viewer user id 7; the org-1 DELETE status and the user's org list vary. */
    private fun fakeGrafana(deleteStatus: Int, userOrgs: String): String {
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        s.createContext("/") { ex ->
            val key = "${ex.requestMethod} ${ex.requestURI.path}"
            synchronized(calls) { calls += key }
            val (status, body) = when {
                key == "GET /api/health" -> 200 to """{"database":"ok"}"""
                key == "POST /api/orgs" -> 409 to """{"message":"Organization name taken"}"""
                key.startsWith("GET /api/orgs/name/") -> 200 to """{"id":2,"name":"MFI demo-a"}"""
                key == "GET /api/datasources/uid/prometheus" -> 404 to """{"message":"not found"}"""
                key == "POST /api/datasources" -> 200 to """{"id":1}"""
                key == "POST /api/dashboards/db" -> 200 to """{"status":"success"}"""
                key == "POST /api/admin/users" -> 412 to """{"message":"user already exists"}"""
                key == "GET /api/users/lookup" -> 200 to """{"id":7,"uid":"u7","login":"mfi-demo-a-viewer","orgId":2}"""
                key == "POST /api/orgs/2/users" -> 409 to """{"message":"already member"}"""
                key == "PATCH /api/orgs/2/users/7" -> 200 to """{"message":"updated"}"""
                key == "DELETE /api/orgs/1/users/7" -> deleteStatus to """{"message":"x"}"""
                key == "GET /api/users/7/orgs" -> 200 to userOrgs
                else -> 500 to """{"message":"unexpected $key"}"""
            }
            ex.requestBody.readAllBytes()
            val bytes = body.toByteArray()
            ex.sendResponseHeaders(status, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        s.start()
        server = s
        return "http://127.0.0.1:${s.address.port}"
    }

    private fun runBootstrap(url: String, tmp: File): Pair<Int, String> {
        val mfis = File(tmp, "mfis.list").apply { writeText("11111111-1111-1111-1111-111111111111 demo-a\n") }
        val proc = try {
            ProcessBuilder("sh", File(deploy, "grafana/bootstrap.sh").path).apply {
                environment().putAll(mapOf(
                    "GRAFANA_URL" to url, "MFI_VIEWER_PASSWORD" to "test-only", "MFIS_FILE" to mfis.path,
                    "DASHBOARD_FILE" to File(deploy, "grafana/dashboards/smss-mfi-kpis.json").path,
                ))
            }.redirectErrorStream(true).start()
        } catch (e: java.io.IOException) {
            null
        }
        assumeTrue(proc != null, "sh not available")
        val out = proc!!.inputStream.bufferedReader().readText()
        assertTrue(proc.waitFor(60, TimeUnit.SECONDS), "bootstrap finished")
        return proc.exitValue() to out
    }

    private fun assumeCurl() = assumeTrue(
        runCatching { ProcessBuilder("curl", "--version").start().waitFor() == 0 }.getOrDefault(false), "curl not available")

    @Test
    fun NFR_OPS_001_viewerRemovedFromThePlatformOrgAndVerifiedOutsideItSucceeds(@TempDir tmp: File) {
        assumeCurl()
        val (code, out) = runBootstrap(fakeGrafana(404, """[{"orgId":2,"name":"MFI demo-a","role":"Viewer"}]"""), tmp)
        assertEquals(0, code, out)
        assertTrue("GET /api/users/7/orgs" in calls, "membership is verified after the DELETE")
    }

    @Test
    fun NFR_OPS_001_bootstrapFailsClosedWhenRemovingTheViewerFromThePlatformOrgFails(@TempDir tmp: File) {
        assumeCurl()
        val (code, out) = runBootstrap(fakeGrafana(500, """[{"orgId":2,"name":"MFI demo-a","role":"Viewer"}]"""), tmp)
        assertNotEquals(0, code, "a failed DELETE must stop the bootstrap: $out")
        assertTrue("FATAL" in out && "HTTP 500" in out, out)
    }

    @Test
    fun NFR_OPS_001_bootstrapFailsClosedWhenTheViewerIsStillInThePlatformOrg(@TempDir tmp: File) {
        assumeCurl()
        val orgs = """[{"orgId":1,"name":"Main Org.","role":"Viewer"},{"orgId":2,"name":"MFI demo-a","role":"Viewer"}]"""
        val (code, out) = runBootstrap(fakeGrafana(200, orgs), tmp)
        assertNotEquals(0, code, "a viewer left in org 1 must stop the bootstrap: $out")
        assertTrue("still a member of the platform org" in out, out)
    }
}
