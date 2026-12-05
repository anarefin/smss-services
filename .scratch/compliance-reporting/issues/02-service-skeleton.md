# 02: Service skeleton on smss-chassis with tenant context, inbox/outbox and health in Compose

**Requirements:** None directly (prefactor for all tickets)

**What to build:** A thin compliance-reporting service that boots on the pinned smss-chassis version, runs in Compose with only infrastructure containers and contract stubs, and shows tenant isolation end to end. It has the Flyway baseline for its own schema with RLS, the event inbox endpoint, the outbox, the audit outbox, exception raising and the daily usage meter, so every later slice only adds business tables and logic.

**Blocked by:** #01 Publish the compliance-reporting contract; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#09 Audit outbox writer (D-03); smss-chassis#10 exception.Raised / exception.Resolved publisher and out-of-order event handling

**Status:** ready-for-agent

- [ ] Service builds and starts alone in Compose with health, readiness and metrics endpoints and a Compose health check; OpenTelemetry trace ID on every log line
- [ ] Flyway baseline for the service's single schema; every table has `mfi_id NOT NULL`, an RLS policy and `FORCE ROW LEVEL SECURITY`; RLS test per table, including "a query without a tenant returns zero rows"
- [ ] Inbox endpoint records `event_id` before acting; a replayed event is a no-op (test)
- [ ] Outbox and audit outbox rows written in the same transaction as the entity change (test that rollback leaves neither)
- [ ] exception.Raised / exception.Resolved publishable through the outbox; exceptions.StatusChanged consumed for exceptions this service raised
- [ ] Daily platform.UsageReported published for this service's meters
- [ ] Only service-to-service calls carrying a Keycloak client-credentials JWT are accepted; outbound calls use the same
- [ ] Errors rendered as RFC 9457 problem+json with stable codes; Idempotency-Key enforcement in place for state-changing POST/PATCH
- [ ] Component tests run on real PostgreSQL (Testcontainers) with RLS on
