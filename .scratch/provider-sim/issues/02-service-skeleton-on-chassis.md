# 02: provider-sim service skeleton on smss-chassis, isolated to the hub

**Requirements:** SIM-001

**What to build:** A standalone provider-sim service that boots on smss-chassis with its own `sim` schema, starts in Docker Compose with a health check alongside only infrastructure containers, and is reachable only on the internal network. It accepts provider-facing calls only from integration-hub (identifying the MFI from the per-MFI simulator credentials the hub presents) and control calls only from sim_operator users and test-automation clients. It is a thin, demoable baseline: a single per-MFI state table with RLS, audit outbox, outbox/inbox wiring, health/readiness/metrics, and a profile switch that refuses to start in production.

**Blocked by:** #01 Publish the provider-sim contract (control API, simulated provider surfaces, interim formats); platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; platform-compose#03 No-egress internal networks and automated egress-refused test; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#06 Idempotency-Key store and replay for state-changing POST/PATCH; smss-chassis#08 Service-to-service client-credentials JWT (outbound client and inbound verification); smss-chassis#09 Audit outbox writer (D-03)

**Status:** ready-for-agent

- [ ] SIM-001: Given a caller that is neither integration-hub nor a sim_operator/test-automation client, when it calls any provider-sim endpoint, then the call is refused with a problem+json error and nothing changes
- [ ] SIM-001: the only outbound HTTP destination configured is the integration-hub callback endpoint; a test proves no other outbound HTTP client exists in the service
- [ ] SIM-001: provider-sim reads and writes only its own schema; Flyway baseline creates the `sim` schema, every table has `mfi_id NOT NULL`, an RLS policy and FORCE ROW LEVEL SECURITY
- [ ] RLS test for the baseline table: a query without tenant context returns zero rows; a query in MFI A never sees MFI B rows
- [ ] Provider-facing calls resolve the tenant from the per-MFI simulator credentials presented by the hub; a mismatch between credentials and a body MFI field is rejected
- [ ] Service refuses to start when the environment is production (provider-sim is non-production only, §19.8 step 5)
- [ ] Inbox endpoint consumes exceptions.StatusChanged idempotently by event_id
- [ ] Health, readiness and metrics endpoints exposed; OpenTelemetry trace ID on every log line; Compose health check passes
- [ ] Open question: how per-MFI simulator credentials generated at onboarding (FR-PLT-040, onboarding stage 2) are made known to provider-sim (shared Vault path, onboarding call, or hub-side registration) — SIM-001 forbids provider-sim calling anything but the hub
