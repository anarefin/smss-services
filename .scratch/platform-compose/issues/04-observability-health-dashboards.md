# 04: Observability stack, health scraping and per-service / per-MFI dashboards

**Requirements:** NFR-OPS-001

**What to build:** The OpenTelemetry collector, Prometheus, Grafana, Loki and Tempo run in the Compose project. Every service's health, readiness and metrics endpoints are scraped, logs carry the trace ID, and Grafana ships provisioned dashboards per service and per MFI showing business KPIs: receipts per hour, pending postings and open exceptions.

**Blocked by:** #02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [x] Collector, Prometheus, Grafana, Loki and Tempo start healthy from the Compose project.
- [x] Every service added from the Compose template is scraped for health, readiness and metrics with no extra configuration (NFR-OPS-001).
- [x] Logs reach Loki with the OpenTelemetry trace ID on every line; a trace can be followed from APISIX into a service in Tempo.
- [x] A dashboard per service and a dashboard per MFI are provisioned as code, showing receipts per hour, pending postings and exceptions.
- [x] Per-MFI dashboards only show the selected MFI's series; an MFI-scoped viewer cannot select another MFI.
- [x] Test NFR-OPS-001: Given a sample service is running, when its readiness fails, then the dashboard and Prometheus target show it as down.

Tests: `build-logic` ObservabilityStackTest + GrafanaMfiBootstrapTest (`NFR_OPS_001_*`); live `deploy/scripts/obs-smoke-test.sh` (59 checks).
Notes: the KPI panels read `smss_receipts_total`, `smss_postings_pending` and `smss_exceptions_open` (convention in `deploy/CONTRACTS.md`). The producers are asked for them in CHANGE-REQUESTS 7–9; the live test proves the panels with a test double. Readiness "down" in Prometheus means `probe_success 0` on the service's `smss-readiness` (blackbox) target. Log lines outside any request, such as startup, carry an empty trace field.
