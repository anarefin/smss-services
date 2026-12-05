# 02: Relay skeleton: boots on smss-chassis with its own schema, health and Compose service

**Requirements:** None in SPEC.md (skeleton)

**What to build:** The relay runs as its own Spring Boot application and Compose service, pinned to a published chassis version, with its own schema for delivery state (per-subscriber position, retry state, dead-letters) under Flyway and RLS, a health/readiness/metrics endpoint, and a Keycloak client-credentials identity for its outbound calls.

**Blocked by:** #01 Publish the cdc-relay contract: event delivery to /events, subscription registry, audit-record delivery and reporting view; platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#08 Service-to-service client-credentials JWT (outbound client and inbound verification)

**Status:** ready-for-agent

- [ ] Starts with only infrastructure containers and contract stubs and reports healthy in Compose.
- [ ] Flyway baseline creates delivery-state tables with mfi_id NOT NULL, RLS and FORCE ROW LEVEL SECURITY; an RLS test per table.
- [ ] Health, readiness and metrics endpoints exposed; trace ID on every log line.
- [ ] Obtains a client-credentials JWT from Keycloak at start.
