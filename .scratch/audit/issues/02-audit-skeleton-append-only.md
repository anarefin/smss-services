# 02: Audit skeleton: boots on smss-chassis with an append-only, day-partitioned log schema

**Requirements:** None in SPEC.md (skeleton)

**What to build:** The audit service runs as its own Spring Boot application and Compose service on a pinned chassis version, with its own schema where the audit log is partitioned by day and the service role can insert and read but never update or delete.

**Blocked by:** #01 Publish the audit contract: POST /audit-records, audit record schema, search/export and root-hash verification APIs; platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint; smss-chassis#08 Service-to-service client-credentials JWT (outbound client and inbound verification)

**Status:** ready-for-agent

- [ ] Starts with only infrastructure containers and reports healthy.
- [ ] Audit log tables have mfi_id NOT NULL, RLS, FORCE ROW LEVEL SECURITY and RLS tests.
- [ ] An UPDATE or DELETE on the audit log by the service role fails (database-level test).
- [ ] Daily partitions are created ahead of time on the chassis clock.
