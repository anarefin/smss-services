# platform-compose – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

None listed in §18.2. Every service still exposes `/events` (inbox endpoint for the relay) and health/readiness/metrics (NFR-OPS-001). Derive any further endpoints from SPEC.md and publish them before implementation.

## Events this package publishes

None in the §18.4 catalogue.

## Events this package consumes

None in the §18.4 catalogue.

## Synchronous dependencies (calls out)

- None.

## Observability conventions every service is held to (platform-compose#04, NFR-OPS-001)

Nothing here needs per-service configuration: the `x-service` Compose anchor and the `smss.spring-service` convention plugin supply it.

| What | Convention |
|---|---|
| Metrics | `GET /actuator/prometheus` on port 8080 (Micrometer Prometheus registry). Prometheus adds the target label `service` = Compose service name. |
| Health / readiness | `GET /actuator/health/liveness` and `/actuator/health/readiness`; 2xx = up. Readiness includes the service's own database (`readinessState,db`). |
| Traces | Micrometer Tracing over OpenTelemetry (`spring-boot-starter-opentelemetry`), OTLP/HTTP to `otel-collector:4318`; W3C `traceparent` continued from APISIX. |
| Logs | stdout, one event per line, with `logging.pattern.correlation` = `[%X{traceId:-},%X{spanId:-},%X{correlation_id:-}] ` (smss-chassis `CorrelationId.LOG_PATTERN`); the collector reads the trace ID from it. |

### Business KPI metrics read by the dashboards

The per-service and per-MFI Grafana dashboards (`grafana/dashboards/`) read these series. Each carries the tag `mfi_id` (the tenant UUID) and no customer data. Producers are asked for them in `contracts/CHANGE-REQUESTS.md`; until they are published, the panels show "No data".

| Prometheus series (Micrometer name) | Type | Producer | Dashboard panel |
|---|---|---|---|
| `smss_receipts_total{mfi_id}` (`smss.receipts`) | counter, +1 per confirmed receipt | collections | Receipts per hour = `increase(...[1h])` |
| `smss_postings_pending{mfi_id}` (`smss.postings.pending`) | gauge, postings not yet posted to the ledger | finance | Pending postings |
| `smss_exceptions_open{mfi_id}` (`smss.exceptions.open`) | gauge, exceptions not yet resolved | exceptions-recon | Open exceptions |

MFI-scoped dashboard viewers query Prometheus only through `prom-label-proxy`, which enforces their `mfi_id`, so a series without `mfi_id` is invisible to them.
