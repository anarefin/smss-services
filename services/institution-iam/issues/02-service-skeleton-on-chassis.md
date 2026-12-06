# 02: Service skeleton on smss-chassis with tenant context, RLS baseline, outbox/inbox and health in Compose

**Requirements:** None directly (enabling prefactor)

**What to build:** A standalone institution-iam Spring Boot application that boots on the pinned smss-chassis version, opens every connection through the chassis tenant context, applies a Flyway baseline for its single schema, and exposes health, readiness and metrics. It publishes through an outbox read by Debezium, accepts consumed events at its events endpoint with an inbox, writes audit records through the audit outbox, and starts in Docker Compose with only infrastructure containers plus contract stubs. A demo shows a tenant-scoped probe row that is invisible without a tenant.

**Blocked by:** #01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#06 Idempotency-Key store and replay for state-changing POST/PATCH; smss-chassis#08 Service-to-service client-credentials JWT (outbound client and inbound verification); smss-chassis#09 Audit outbox writer (D-03); smss-chassis#10 exception.Raised / exception.Resolved publisher and out-of-order event handling

**Status:** ready-for-agent

- [ ] Service depends on smss-chassis by published version only, never as a project dependency
- [ ] Flyway baseline creates the one service schema with outbox, inbox and audit outbox tables; every MFI table has mfi_id NOT NULL, an RLS policy and FORCE ROW LEVEL SECURITY, and the service role has no BYPASSRLS
- [ ] RLS test: a query without tenant context returns zero rows and no error that leaks schema names
- [ ] Inbox records event_id before a handler runs; a redelivered event is a no-op
- [ ] Only calls carrying a Keycloak client-credentials JWT are accepted; outgoing calls use the same
- [ ] Health, readiness and metrics endpoints respond; every log line carries the OpenTelemetry trace ID
- [ ] Own Dockerfile and Compose service with a health check; the service starts with infrastructure containers plus contract stubs only
- [ ] Unknown errors return RFC 9457 problem+json with a stable code
