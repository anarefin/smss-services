# 02: Service skeleton on smss-chassis with tenancy, outbox and inbox baseline

**Requirements:** None (platform baseline for all tickets; D-03, D-04, D-14, D-16, D-29, D-30)

**What to build:** customer-origination starts as its own container in the Compose stack, reports healthy, and proves the platform non-negotiables on a trivial path: every connection runs in the caller's tenant, the schema is created by Flyway with RLS forced, an outbox row and an audit record are written in the same transaction as a change, and an event posted to the inbox endpoint is recorded once and ignored on redelivery. Service-to-service calls require a Keycloak client-credentials JWT.

**Blocked by:** #01 Publish the customer-origination contract; platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#06 Idempotency-Key store and replay for state-changing POST/PATCH; smss-chassis#08 Service-to-service client-credentials JWT (outbound client and inbound verification); smss-chassis#09 Audit outbox writer (D-03); smss-chassis#10 exception.Raised / exception.Resolved publisher and out-of-order event handling; smss-chassis#13 Field-level encryption with keyed-hash search for NIDA number, phone and date of birth

**Status:** ready-for-agent

- [ ] Service depends on smss-chassis by published version only; builds and starts alone with only infrastructure containers plus contract stubs
- [ ] Flyway baseline creates the single schema `customer_origination` with outbox, inbox and audit_outbox tables; every table has `mfi_id NOT NULL`, an RLS policy and FORCE ROW LEVEL SECURITY
- [ ] RLS test: a query without tenant context returns zero rows; a query under MFI A never sees MFI B rows
- [ ] Inbox endpoint records `event_id` before dispatching; a duplicate event is acknowledged without side effects
- [ ] Idempotency-Key replay on a state-changing POST returns the original response
- [ ] Errors are RFC 9457 problem+json with stable codes; unauthenticated service calls are rejected
- [ ] Health, readiness and metrics endpoints exposed; trace ID on every log line; Compose health check green
- [ ] Temporal worker registered for this service's task queue (no workflows yet)
