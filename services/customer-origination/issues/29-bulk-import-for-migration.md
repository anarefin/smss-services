# 29: Bulk import of members, groups, memberships and guarantors

**Requirements:** None in SPEC (D-18)

**What to build:** migration-service promotes legacy data through a bulk import that validates in dry-run mode and writes in commit mode, applying the same member, duplicate, group and guarantor rules as normal capture and emitting the same events.

**Blocked by:** #03 Register individual and business members with duplicate detection; #07 Groups, memberships and group lifecycle; #13 Guarantors, draft collateral and application documents

**Status:** ready-for-agent

- [ ] Dry-run returns a per-row validation report and writes nothing; commit writes atomically per batch with Idempotency-Key
- [ ] Batch path uses native SQL / JDBC under tenant context; outbox rows written in the same transaction
- [ ] Tests named after D-18
