# 02: Rule-engine skeleton: boots on smss-chassis with schema, outbox/inbox and health in Compose

**Requirements:** None in SPEC.md (skeleton)

**What to build:** The rule engine runs as its own Spring Boot application and Compose service on a pinned chassis version, with its own schema under Flyway, outbox and inbox tables, POST /events wired to the inbox, audit outbox, health and a service JWT.

**Blocked by:** #01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved; platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#06 Idempotency-Key store and replay for state-changing POST/PATCH

**Status:** ready-for-agent

- [ ] Starts with only infrastructure containers and reports healthy.
- [ ] Outbox, inbox and audit_outbox tables with mfi_id NOT NULL, RLS and RLS tests.
- [ ] POST /events accepts relay deliveries and deduplicates by event_id.
