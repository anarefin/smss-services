# 02: Service skeleton with object store, key service and scanner wiring

**Requirements:** None directly (platform baseline: NFR-OPS-001, NFR-ARC-001, D-03, D-14)

**What to build:** A thin, bootable documents service that starts in Compose with only infrastructure containers. It runs on smss-chassis with tenant context, its own schema and Flyway baseline, the inbox endpoint, outbox and audit outbox. Readiness reflects the S3-compatible store, the key service and the virus scanner. A demo shows the container healthy and readiness failing when the scanner is down.

**Blocked by:** #01 Publish the documents contract; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#09 Audit outbox writer (D-03)

**Status:** ready-for-agent

- [ ] Service builds and starts alone from its own Dockerfile and Compose service with a passing health check
- [ ] Flyway baseline creates its own schema only; inbox/outbox tables have `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and RLS tests on real PostgreSQL
- [ ] Readiness reports not-ready when object storage, the key service or the scanner is unreachable
- [ ] No call leaves the Compose network (INT-005)
- [ ] Inbox records `event_id` before acting; a redelivery is a no-op
- [ ] Health, readiness, metrics; OpenTelemetry trace ID on every log line
