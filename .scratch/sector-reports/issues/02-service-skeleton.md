# 02: Service skeleton with tenant context and read access to the reporting store

**Requirements:** None directly (prefactor for all tickets)

**What to build:** A thin sector-reports service that boots on the pinned smss-chassis version, runs alone in Compose with infrastructure containers and contract stubs, has its own schema with RLS, inbox/outbox, audit outbox, exception events and usage metering, and holds a read-only connection to the reporting store that can be pointed at synthetic projections until compliance-reporting's projector is live.

**Blocked by:** #01 Publish the sector-reports contract; compliance-reporting#01 Publish the compliance-reporting contract; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#09 Audit outbox writer (D-03); smss-chassis#10 exception.Raised / exception.Resolved publisher and out-of-order event handling

**Status:** ready-for-agent

- [ ] Service builds and starts alone in Compose with health, readiness and metrics endpoints and a health check; trace ID on every log line
- [ ] Flyway baseline for the service's single schema; every MFI-scoped table has `mfi_id NOT NULL`, RLS and `FORCE ROW LEVEL SECURITY`, with an RLS test
- [ ] Reporting-store access is read-only (write attempt fails in a test)
- [ ] Inbox records `event_id` before acting; outbox and audit outbox rows written in the same transaction as the change; exceptions.StatusChanged consumed for raised exceptions
- [ ] Daily platform.UsageReported published
- [ ] Service-to-service calls carry a Keycloak client-credentials JWT
- [ ] Synthetic reporting-store fixture available for component tests on real PostgreSQL (Testcontainers)
