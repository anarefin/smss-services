# 02: Service skeleton on smss-chassis

**Requirements:** None directly (platform baseline: NFR-OPS-001, NFR-ARC-001, D-03, D-14)

**What to build:** A thin, bootable finance service that starts in Compose with only infrastructure containers and contract stubs. It runs on smss-chassis with tenant context, the finance schema with a Flyway baseline, the events inbox endpoint, outbox and audit outbox, a Temporal worker connection and health/readiness/metrics. A demo shows the container healthy and an inbox delivery recorded once.

**Blocked by:** #01 Publish the finance contract; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#09 Audit outbox writer (D-03); smss-chassis#10 exception.Raised / exception.Resolved publisher and out-of-order event handling

**Status:** ready-for-agent

- [ ] Service builds and starts alone from its own Dockerfile and Compose service with a passing health check
- [ ] Flyway baseline creates only the finance schema; inbox/outbox tables have `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and RLS tests on real PostgreSQL
- [ ] A query without tenant context returns zero rows (test)
- [ ] Inbox records `event_id` before acting; a redelivered event is a no-op
- [ ] Temporal worker registers and readiness reflects Temporal availability
- [ ] Health, readiness, metrics; OpenTelemetry trace ID on every log line; non-client-credentials service calls rejected with problem+json
