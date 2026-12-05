# 02: Service skeleton – boots on smss-chassis with tenancy, RLS baseline, outbox/inbox and Compose health

**Requirements:** platform baseline (no SPEC ID; D-03, D-04, D-14, D-16, D-23)

**What to build:** A thin, demoable payment-tracker that starts alone in Compose with only infrastructure containers and contract stubs, pins smss-chassis by version, runs every query in the tenant context, has a Flyway baseline for its own schema, exposes the inbox endpoint for the relay and health/readiness/metrics, and writes audit and outbox rows the chassis way.

**Blocked by:** #01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view); platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#06 Idempotency-Key store and replay for state-changing POST/PATCH; smss-chassis#08 Service-to-service client-credentials JWT (outbound client and inbound verification); smss-chassis#09 Audit outbox writer (D-03); smss-chassis#10 exception.Raised / exception.Resolved publisher and out-of-order event handling

**Status:** ready-for-agent

- [ ] The service builds and starts on its own with its Dockerfile and Compose service; the Compose health check goes green with only infrastructure and contract stubs running.
- [ ] Flyway baseline creates the `payment_tracker` schema with outbox, inbox and audit_outbox tables; each has `mfi_id NOT NULL`, an RLS policy and FORCE ROW LEVEL SECURITY, each covered by an RLS test on real PostgreSQL (Testcontainers).
- [ ] A query without tenant context returns zero rows (tested).
- [ ] POST /events accepts relay deliveries, records `event_id` in the inbox and ignores a duplicate delivery (tested).
- [ ] Only service-to-service calls with a Keycloak client-credentials JWT are accepted; calls without one get 401 problem+json.
- [ ] Health, readiness and metrics endpoints are exposed; every log line carries the OpenTelemetry trace ID.
- [ ] A daily platform.UsageReported is published for the service's meters (D-23) via the outbox.
