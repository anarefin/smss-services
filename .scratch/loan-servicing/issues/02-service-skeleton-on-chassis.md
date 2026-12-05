# 02: Service skeleton on smss-chassis (tenant context, RLS baseline, outbox/inbox, health)

**Requirements:** None directly (prefactor for all; D-03, D-04, D-14, D-23, D-29)

**What to build:** A loan-servicing application that boots alone in Compose against infrastructure plus contract stubs, with its own `loan_servicing` schema under Flyway, tenant context on every connection, a transactional outbox and an idempotent event inbox, audit outbox, exception raising and a daily usage report. Demo: the service is healthy in Compose, an inbound test event is recorded once in the inbox even when delivered twice, and a query without tenant returns zero rows.

**Blocked by:** #01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view); cdc-relay#03 Tracer: read one database's WAL and deliver outbox inserts to subscriber /events; platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#06 Idempotency-Key store and replay for state-changing POST/PATCH; smss-chassis#08 Service-to-service client-credentials JWT (outbound client and inbound verification); smss-chassis#09 Audit outbox writer (D-03)

**Status:** ready-for-agent

- [ ] Service builds and starts alone in Compose with infrastructure and contract stubs only; health, readiness and metrics endpoints are green; every log line carries the OpenTelemetry trace ID.
- [ ] Flyway baseline creates the outbox, inbox and audit_outbox tables, each with `mfi_id NOT NULL`, an RLS policy and FORCE ROW LEVEL SECURITY; an RLS test proves a second MFI sees nothing and a query without tenant returns zero rows.
- [ ] Inbound events are accepted only with a Keycloak client-credentials JWT; the inbox records `event_id` before acting, so a redelivered event is a no-op.
- [ ] Errors are RFC 9457 problem+json with stable codes; a state-changing request without Idempotency-Key is rejected, and a replay with the same key returns the original result.
- [ ] `exception.Raised` / `exception.Resolved` can be emitted through the outbox and `exceptions.StatusChanged` is consumed for exceptions this service raised (D-04).
- [ ] A daily `platform.UsageReported` is emitted for the meters this service owns (D-23).
- [ ] Rule-engine and institution-iam clients exist with client-credentials JWT and contract-stub tests.
