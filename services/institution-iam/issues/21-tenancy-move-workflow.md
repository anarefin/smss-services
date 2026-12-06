# 21: TenancyMove workflow between tenancy levels

**Requirements:** FR-PLT-013

**What to build:** An SSE operator schedules a move of an MFI between pooled, dedicated-schema and dedicated-database levels. The TenancyMove Temporal workflow freezes writes after branch-day close, copies data, verifies row counts and control totals per table, switches the tenant directory and unfreezes, inside the allowed window. (FR-PLT-013 is assigned to institution-iam by SHARED-CORE although not in SPEC.md.)

**Blocked by:** #03 MFI register import, admission check and tenant directory; #14 Branch day open and normal close with close-readiness checks; smss-chassis#16 Temporal worker and workflow conventions (tenant-aware workers, deterministic IDs, activity idempotency)

**Status:** ready-for-agent

- [ ] FR-PLT-013: the move can start only after branch-day close for every branch of the MFI and only outside 06:00–22:00 EAT
- [ ] FR-PLT-013: row counts and control totals are verified per table before the directory switch; a mismatch aborts, compensates and leaves the old placement active
- [ ] FR-PLT-013: the directory switch adds a placement-history row and invalidates the tenant-resolver cache
- [ ] FR-PLT-013: target downtime under 2 hours [Default] from the rule engine (key and version recorded); exceeding it raises an exception
- [ ] Workflow ID is deterministic from mfi_id and move id
- [ ] Open question: copying other services' schemas crosses the one-owner rule. Who performs the copy (platform-compose tooling, or per-service move endpoints)?
