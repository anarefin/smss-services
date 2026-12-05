# 16: Temporal worker and workflow conventions (tenant-aware workers, deterministic IDs, activity idempotency)

**Requirements:** none (D-24 workflow support)

**What to build:** Services that run long-lived workflows (payout saga, maker-checker, period close, onboarding, collateral disposal, return submission) get one shared way to do it. The chassis provides worker bootstrap against the Compose Temporal server, tenant context propagated from workflow to activities, deterministic workflow IDs from business keys, activities that carry an Idempotency-Key and write entity + outbox in one transaction, and a test kit with the Temporal test server.

**Blocked by:** #01 First published chassis artifact (0.1.0) with the public API surface and contract registry skeleton; #02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); #04 Transactional outbox + §18.3 event envelope; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [x] A workflow started for MFI A runs every activity with tenant A; an activity without tenant context reads zero rows.
- [x] Starting the same business key twice yields one workflow (deterministic ID) and the second start returns the existing run.
- [x] An activity retried after a crash does not double-write: entity and outbox row are idempotent on the activity's Idempotency-Key.
- [x] Task queue naming, retry policy defaults and timeouts are documented conventions with sane defaults overridable per workflow.
- [x] Test kit lets a service unit-test its workflow with time skipping; published as a chassis minor version.
