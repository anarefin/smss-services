# 02: Service skeleton on smss-chassis

**Requirements:** None directly (platform baseline: NFR-OPS-001, NFR-ARC-001, D-03, D-14)

**What to build:** A thin, bootable exceptions-recon service that starts in Compose with only infrastructure containers and contract stubs. It runs on smss-chassis with tenant context, its own schema with a Flyway baseline, the events inbox endpoint, outbox and audit outbox wiring, and health/readiness/metrics. A demo shows the container healthy and an inbox delivery being recorded once and ignored on redelivery.

**Blocked by:** #01 Publish the exceptions-recon contract; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#09 Audit outbox writer (D-03)

**Status:** ready-for-agent

- [ ] Service builds and starts alone from its own Dockerfile and Compose service with a passing health check
- [ ] Flyway baseline creates the service's own schema only; inbox/outbox tables carry `mfi_id NOT NULL`, an RLS policy and FORCE ROW LEVEL SECURITY, each covered by an RLS test on real PostgreSQL
- [ ] A query without tenant context returns zero rows (test)
- [ ] The events inbox endpoint records `event_id` before acting; a redelivered event is a no-op (test)
- [ ] Health, readiness and metrics endpoints exposed; every log line carries the OpenTelemetry trace ID
- [ ] Unauthenticated or non-client-credentials service calls are rejected with RFC 9457 problem+json
