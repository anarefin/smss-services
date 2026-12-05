# 02: Notifications skeleton: boots on smss-chassis with schema, inbox and health in Compose

**Requirements:** None in SPEC.md (skeleton)

**What to build:** The notifications service runs as its own Spring Boot application and Compose service on a pinned chassis version, with its own schema under Flyway, outbox, inbox, audit outbox, POST /events and a service JWT for calls to integration-hub and customer-origination.

**Blocked by:** #01 Publish the notifications contract: consumed-event subscriptions, template administration, delivery-status read API and reporting view; platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#06 Idempotency-Key store and replay for state-changing POST/PATCH; smss-chassis#08 Service-to-service client-credentials JWT (outbound client and inbound verification)

**Status:** ready-for-agent

- [ ] Starts with only infrastructure containers and contract stubs and reports healthy.
- [ ] Baseline tables have mfi_id NOT NULL, RLS, FORCE ROW LEVEL SECURITY and RLS tests.
- [ ] POST /events deduplicates by event_id.
