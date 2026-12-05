# 02: integration-hub skeleton on smss-chassis with no-egress proof

**Requirements:** INT-005

**What to build:** A standalone integration-hub service that boots on smss-chassis with its own `hub` schema (raw messages, provider config), RLS baseline, outbox/inbox and audit outbox wiring, health in Docker Compose on the internal network only. As owner of INT-005, it ships the automated test that proves no SMSS workload, including the hub and the simulators, can open a connection to a host outside the SMSS environment.

**Blocked by:** #01 Publish the integration-hub contract (13 ports, callback intake, hub events); platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; platform-compose#03 No-egress internal networks and automated egress-refused test; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#06 Idempotency-Key store and replay for state-changing POST/PATCH; smss-chassis#08 Service-to-service client-credentials JWT (outbound client and inbound verification); smss-chassis#09 Audit outbox writer (D-03)

**Status:** ready-for-agent

- [ ] INT-005: an automated test, runnable in every environment, attempts egress to an internet host from the hub container (and from provider-sim's network) and proves it is refused
- [ ] INT-005: the hub's only configured outbound destinations are provider-sim, Vault, payment-tracker, Keycloak and in-network services; no provider SDK or external host is configured
- [ ] Flyway baseline for the `hub` schema; every table `mfi_id NOT NULL`, RLS policy, FORCE ROW LEVEL SECURITY; RLS test for the baseline table (no tenant → zero rows)
- [ ] Inbox endpoint consumes exceptions.StatusChanged idempotently by event_id
- [ ] Only callers with a Keycloak client-credentials JWT are accepted on port endpoints
- [ ] Health, readiness, metrics; OpenTelemetry trace ID on every log line; Compose health check passes with only infrastructure containers plus contract stubs
