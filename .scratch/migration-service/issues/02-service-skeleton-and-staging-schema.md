# 02: Service skeleton – boots on smss-chassis with the staging schema, tenancy, outbox/inbox and Compose health

**Requirements:** platform baseline (no SPEC ID; D-03, D-04, D-14, D-16, D-18, D-23)

**What to build:** A thin, demoable migration-service that starts alone in Compose with only infrastructure containers and contract stubs, pins smss-chassis and smss-loan-math by published version, has a Flyway baseline for its own staging schema, runs every query in the tenant context, exposes the inbox endpoint and health/readiness/metrics, and writes audit and outbox rows the chassis way.

**Blocked by:** #01 Publish the migration-service contract (OpenAPI, events, reporting view); platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#06 Idempotency-Key store and replay for state-changing POST/PATCH; smss-chassis#08 Service-to-service client-credentials JWT (outbound client and inbound verification); smss-chassis#09 Audit outbox writer (D-03); smss-chassis#10 exception.Raised / exception.Resolved publisher and out-of-order event handling; smss-loan-math#01 Published versioned artifact – public calculation API surface, money/rounding conventions and golden-vector bundle format

**Status:** ready-for-agent

- [ ] The service builds and starts on its own with its Dockerfile and Compose service; the Compose health check goes green with only infrastructure and contract stubs running.
- [ ] Flyway baseline creates the migration staging schema with outbox, inbox and audit_outbox tables, each with `mfi_id NOT NULL`, an RLS policy and FORCE ROW LEVEL SECURITY, each covered by an RLS test on real PostgreSQL (Testcontainers).
- [ ] A query without tenant context returns zero rows (tested).
- [ ] POST /events records `event_id` in the inbox and ignores duplicates; exceptions.StatusChanged for exceptions this service raised is consumed.
- [ ] Only service-to-service calls with a Keycloak client-credentials JWT are accepted; outbound calls use the same.
- [ ] Health, readiness and metrics endpoints; OpenTelemetry trace ID on every log line; daily platform.UsageReported published via the outbox.
