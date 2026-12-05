package com.smss.buildlogic

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * platform-compose#04 (NFR-OPS-001): observability stack, scraping, trace/log correlation and dashboards,
 * checked on the resolved Compose model and the configuration files. Compose-model checks are skipped when
 * the Docker CLI is absent. The running-stack counterpart is deploy/scripts/obs-smoke-test.sh.
 */
class ObservabilityStackTest {

    private val deploy = File(repoRoot, "deploy")
    private val json = ObjectMapper()
    private val services: List<String> =
        File(deploy, "bootstrap/services.list").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    private val obsContainers = listOf(
        "otel-collector", "prometheus", "loki", "tempo", "grafana", "blackbox-exporter", "prom-label-proxy",
    )
    private val kpiMetrics = listOf("smss_receipts_total", "smss_postings_pending", "smss_exceptions_open")

    private fun config(): JsonNode {
        val cmd = listOf("docker", "compose", "-f", File(deploy, "docker-compose.yml").path,
            "--profile", "obs", "config", "--format", "json")
        val proc = try {
            ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        } catch (e: java.io.IOException) {
            null
        }
        val text = proc?.inputStream?.bufferedReader()?.readText()
        assumeTrue(proc != null && proc.waitFor(60, TimeUnit.SECONDS) && proc.exitValue() == 0, "docker compose CLI not available")
        return json.readTree(text)
    }

    private fun dashboard(name: String): JsonNode = json.readTree(File(deploy, "grafana/dashboards/$name.json"))

    private fun exprs(d: JsonNode): List<String> =
        d.path("panels").values().flatMap { p -> p.path("targets").values().map { it.path("expr").asString() } }

    @Test
    fun NFR_OPS_001_collectorPrometheusGrafanaLokiAndTempoStartFromTheComposeProjectWithHealthChecks() {
        val svc = config().path("services")
        for (name in obsContainers) {
            val s = svc.path(name)
            assertFalse(s.isMissingNode, "$name is in the Compose project")
            assertEquals("obs", s.path("profiles").first().asString(), "$name is in profile obs")
            assertFalse(s.path("healthcheck").path("test").isMissingNode, "$name has a health check")
            assertFalse(s.path("mem_limit").isMissingNode, "$name has a memory cap")
        }
        // distroless images (no shell, no HTTP client) check themselves with the busybox obs-bootstrap provides
        for (name in listOf("otel-collector", "loki", "tempo")) {
            val s = svc.path(name)
            assertEquals("/obs-tools/busybox", s.path("healthcheck").path("test")[1].asString(), "$name health check tool")
            assertEquals("service_completed_successfully", s.path("depends_on").path("obs-bootstrap").path("condition").asString())
        }
        for (name in listOf("obs-bootstrap", "grafana-bootstrap")) assertEquals("no", svc.path(name).path("restart").asString(), "$name is a one-shot")
        val collector = File(deploy, "otel/collector.yaml").readText()
        assertTrue("health_check" in collector && "otlp_grpc/tempo" in collector && "otlp_http/loki" in collector)
    }

    @Test
    fun NFR_OPS_001_everyServiceAddedFromTheComposeTemplateIsScrapedForHealthReadinessAndMetricsWithNoExtraConfiguration(@TempDir tmp: File) {
        // Given the service list every template entry is registered in, when obs-bootstrap runs,
        // then each service is a Prometheus target of the metrics, readiness and health jobs.
        val sd = File(tmp, "sd")
        val proc = ProcessBuilder("sh", File(deploy, "obs/bootstrap.sh").path)
            .apply { environment().putAll(mapOf("SERVICES_FILE" to File(deploy, "bootstrap/services.list").path, "SD_DIR" to sd.path, "TOOLS_DIR" to "")) }
            .redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText()
        assertEquals(0, proc.waitFor(), out)
        val targets = json.readTree(File(sd, "smss-services.json"))
        assertEquals(services.map { "$it:8080" }, targets.values().map { it.path("targets")[0].asString() })
        assertEquals(services, targets.values().map { it.path("labels").path("service").asString() })

        val prom = File(deploy, "prometheus/prometheus.yml").readText()
        for (job in listOf("smss-metrics", "smss-readiness", "smss-health")) {
            val block = prom.substringAfter("job_name: $job").substringBefore("- job_name:")
            assertTrue("/etc/prometheus/sd/smss-services.json" in block, "$job uses the generated target list")
        }
        assertTrue("/actuator/prometheus" in prom && "/actuator/health/readiness" in prom && "/actuator/health/liveness" in prom)

        val svc = config().path("services")
        assertTrue(svc.path("obs-bootstrap").path("volumes").any { it.path("source").asString().endsWith("bootstrap/services.list") })
        assertTrue(svc.path("prometheus").path("volumes").any { it.path("target").asString() == "/etc/prometheus/sd" })
        // the template carries nothing observability-specific: a new entry needs no extra configuration
        val template = File(deploy, "templates/service.compose.yml").readText()
        assertFalse(Regex("prometheus|scrape|otel", RegexOption.IGNORE_CASE).containsMatchIn(template.substringAfter("__SERVICE__:")))
        // and every service exposes the endpoints (actuator + Prometheus registry from the convention plugin)
        val convention = File(repoRoot, "build-logic/src/main/kotlin/smss.spring-service.gradle.kts").readText()
        assertTrue("spring-boot-starter-actuator" in convention && "micrometer-registry-prometheus" in convention)
    }

    @Test
    fun NFR_OPS_001_logsReachLokiWithTheOpenTelemetryTraceIdAndTracesRunFromApisixIntoTheService() {
        val svc = config().path("services")
        // services: OTLP traces to the collector, trace ID in the log pattern, readiness includes the database
        for (s in services) {
            val env = svc.path(s).path("environment")
            assertEquals("http://otel-collector:4318/v1/traces", env.path("MANAGEMENT_OPENTELEMETRY_TRACING_EXPORT_OTLP_ENDPOINT").asString(), s)
            assertTrue("%X{traceId" in env.path("LOGGING_PATTERN_CORRELATION").asString(), "$s logs the trace ID")
            assertEquals("readinessState,db", env.path("MANAGEMENT_ENDPOINT_HEALTH_GROUP_READINESS_INCLUDE").asString())
            // errors answered inside the traced request (no untraced Tomcat /error dispatch log lines)
            assertEquals("true", env.path("SPRING_MVC_PROBLEMDETAILS_ENABLED").asString(), s)
            // exemplars off: Boot's lazy exemplar SpanContext can deadlock startup (see ServiceConventionTest PC04)
            assertEquals("none", env.path("MANAGEMENT_TRACING_EXEMPLARS_INCLUDE").asString(), s)
            assertTrue(svc.path(s).path("logging").path("options").path("labels").asString().contains("com.docker.compose.service"))
        }
        val convention = File(repoRoot, "build-logic/src/main/kotlin/smss.spring-service.gradle.kts").readText()
        assertTrue("spring-boot-starter-opentelemetry" in convention, "every service traces with OpenTelemetry")

        // collector: container logs -> trace ID parsed from the line -> Loki
        val collector = File(deploy, "otel/collector.yaml").readText()
        assertTrue("/var/lib/docker/containers/*/*-json.log" in collector)
        assertTrue(svc.path("otel-collector").path("volumes").any { it.path("target").asString() == "/var/lib/docker/containers" })
        val regex = Regex(collector.substringAfter("regex: '").substringBefore("'").replace("?P<trace_id>", "?<traceid>").replace("?P<span_id>", "?<spanid>"))  // Go RE2 names -> Java names
        val chassisLine = "2026-12-05T10:00:00.000Z  INFO 1 --- [aml] [nio-8080-exec-1] [4bf92f3577b34da6a3ce929d0e0e4736,00f067aa0ba902b7,c-1] c.s.a.X : hello"
        val bootDefault = "INFO [aml] [4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7] c.s.a.X : hello"
        for (line in listOf(chassisLine, bootDefault)) {
            val m = regex.find(line) ?: error("no trace ID found in: $line")
            assertEquals("4bf92f3577b34da6a3ce929d0e0e4736", m.groups["traceid"]!!.value)
            assertEquals("00f067aa0ba902b7", m.groups["spanid"]!!.value)
        }
        assertTrue(Regex("trace:\\s+trace_id: \\{ parse_from: attributes.trace_id }").containsMatchIn(collector))

        // APISIX: opentelemetry plugin on every service route, spans to the collector
        assertTrue("- opentelemetry" in File(deploy, "apisix/config.yaml").readText())
        val routes = File(deploy, "apisix/routes.sh").readText()
        assertTrue("plugin_metadata/opentelemetry" in routes && "otel-collector:4318" in routes)
        assertTrue("\\\"opentelemetry\\\": { \\\"sampler\\\"" in routes.substringAfter("for svc in"), "per-service route traces")

        // Grafana: trace ID in Loki links to Tempo and back
        val ds = File(deploy, "grafana/provisioning/datasources/datasources.yaml").readText()
        assertTrue("matcherRegex: trace_id" in ds && "datasourceUid: tempo" in ds && "tracesToLogsV2" in ds)
    }

    @Test
    fun NFR_OPS_001_aDashboardPerServiceAndPerMfiIsProvisionedAsCodeShowingReceiptsPerHourPendingPostingsAndExceptions() {
        val provider = File(deploy, "grafana/provisioning/dashboards/dashboards.yaml").readText()
        assertTrue("/var/lib/grafana/dashboards/smss" in provider)
        val grafana = config().path("services").path("grafana")
        assertTrue(grafana.path("volumes").any { it.path("target").asString() == "/var/lib/grafana/dashboards/smss" })

        val service = dashboard("smss-service")
        assertEquals("service", service.path("templating").path("list")[0].path("name").asString())
        val se = exprs(service)
        for (m in kpiMetrics) assertTrue(se.any { m in it && "service=\"\$service\"" in it }, "service dashboard shows $m")
        assertTrue(se.any { "increase(smss_receipts_total" in it && "[1h]" in it }, "receipts per hour")
        assertTrue(se.any { "smss:service_ready" in it } && se.any { "smss:service_metrics_up" in it })

        val mfi = dashboard("smss-mfi-kpis")
        assertEquals("mfi_id", mfi.path("templating").path("list")[0].path("name").asString())
        val me = exprs(mfi)
        for (m in kpiMetrics) assertTrue(me.any { m in it }, "MFI dashboard shows $m")
        assertTrue(dashboard("smss-services-overview").path("panels").size() > 0)

        val rules = File(deploy, "prometheus/rules/smss-service-status.yml").readText()
        assertTrue("record: smss:service_ready" in rules && "job=\"smss-readiness\"" in rules)
    }

    @Test
    fun NFR_OPS_001_perMfiDashboardsShowOnlyTheSelectedMfiAndAnMfiScopedViewerCannotSelectAnotherMfi() {
        // every KPI query of the MFI dashboard is filtered by the selected MFI
        for (e in exprs(dashboard("smss-mfi-kpis"))) assertTrue("mfi_id=\"\$mfi_id\"" in e, "query filtered by the selected MFI: $e")

        // MFI viewers live in their own Grafana organisation whose Prometheus is prom-label-proxy, which enforces
        // the MFI's mfi_id on every query and label lookup and rejects a query for another MFI
        val svc = config().path("services")
        val proxy = svc.path("prom-label-proxy").path("command").values().map { it.asString() }
        assertTrue("-label=mfi_id" in proxy && "-header-name=X-Smss-Mfi-Id" in proxy && "-error-on-replace" in proxy && "-enable-label-apis" in proxy)
        val env = svc.path("grafana").path("environment")
        assertEquals("false", env.path("GF_USERS_VIEWERS_CAN_EDIT").asString())
        assertEquals("false", env.path("GF_AUTH_ANONYMOUS_ENABLED").asString())
        val boot = File(deploy, "grafana/bootstrap.sh").readText()
        assertTrue("X-Smss-Mfi-Id" in boot && "\"role\":\"Viewer\"" in boot && "smss-mfi-kpis.json" in boot)
        assertTrue("remove_from_platform_org \"\$uid\"" in boot && "|| true" !in boot,
            "an MFI viewer is removed from the platform organisation, failing closed (GrafanaMfiBootstrapTest)")
        val mfis = File(deploy, "grafana/mfis.list").readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertTrue(mfis.size >= 2 && mfis.all { Regex("[0-9a-f-]{36} [a-z0-9-]+").matches(it) }, "synthetic MFIs: $mfis")
    }

    @Test
    fun NFR_AVL_001_prometheusKeepsAtLeast35DaysWithNoSizeCapThatCouldCutTheMonthlyWindow() {
        val compose = File(deploy, "docker-compose.yml").readText()
        assertFalse(compose.contains("storage.tsdb.retention.size"), "no size cap on Prometheus retention")
        val days = Regex("storage\\.tsdb\\.retention\\.time=\\$\\{PROMETHEUS_RETENTION:-(\\d+)d}").find(compose)
        assertTrue(days != null && days.groupValues[1].toInt() >= 35, "retention.time default >= 35d")
    }
}
