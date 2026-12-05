# 02: Collections service skeleton on smss-chassis

**Requirements:** None (prefactor; enables all slices)

**What to build:** The collections service builds, starts alone in Compose with only infrastructure containers plus contract stubs, and reports healthy. It runs on the pinned smss-chassis version with tenant context on every connection, a Flyway baseline for the `collections` schema, the outbox, inbox and audit-outbox tables, an event inbox endpoint that records `event_id` before dispatch, and the platform hooks every service owes (exception events, daily usage report). This is a thin, demoable tracer: a no-op event delivered twice is processed once.

**Blocked by:** #01 Publish the collections contract (OpenAPI, event schemas, reporting view); platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#06 Idempotency-Key store and replay for state-changing POST/PATCH; smss-chassis#08 Service-to-service client-credentials JWT (outbound client and inbound verification); smss-chassis#09 Audit outbox writer (D-03); smss-chassis#10 exception.Raised / exception.Resolved publisher and out-of-order event handling

**Status:** ready-for-agent

- [ ] Service depends on smss-chassis by published version only; builds and starts alone; Compose service has a health check; health, readiness and metrics endpoints exposed; OpenTelemetry trace ID on every log line.
- [ ] Flyway baseline creates the `collections` schema with outbox, inbox and audit-outbox tables; every table has `mfi_id NOT NULL`, an RLS policy and `FORCE ROW LEVEL SECURITY`.
- [ ] RLS test per baseline table: a query without tenant context returns zero rows; a query under MFI A never sees MFI B rows (Testcontainers PostgreSQL, RLS on).
- [ ] Event inbox endpoint accepts only Keycloak client-credentials JWT callers, records `event_id` before acting, and ignores a redelivered event.
- [ ] Unauthenticated or wrong-audience service calls are rejected with problem+json and a stable code.
- [ ] A sample state change writes entity, outbox row and audit-outbox row in one transaction; a forced failure rolls back all three.
- [ ] `exception.Raised` / `exception.Resolved` can be published through the outbox; `exceptions.StatusChanged` is consumed for exceptions this service raised.
- [ ] A daily `platform.UsageReported` is emitted for the meters collections owns (D-23).
- [ ] Rule-engine client in place: every `[Default]` value is fetched via `POST /evaluate` and the rule key + version are stored with the decision that used it; `rule.RuleVersionApproved` refreshes cached values.
