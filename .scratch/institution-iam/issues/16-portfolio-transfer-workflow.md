# 16: Portfolio transfer between officers or branches

**Requirements:** FR-INS-004

**What to build:** A branch manager starts a dated portfolio transfer of centres (with their members and loans) from one officer or branch to another. A PortfolioTransfer Temporal workflow first checks with collections whether the old officer's device has unsynced items and waits until it has pushed or been blocked (device-loss route), then emits institution.PortfolioTransferred. customer-origination, loan-servicing and collections each apply it with history and acknowledge; the transfer completes when all three have acknowledged (D-22).

**Blocked by:** #06 MFI profile and organisation tree (regions, branches, centres); #08 DFA device enrolment, blocking and joiner-mover-leaver revocation; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); smss-chassis#16 Temporal worker and workflow conventions (tenant-aware workers, deterministic IDs, activity idempotency)

**Status:** ready-for-agent

- [ ] FR-INS-004: a transfer record holds transfer id, centres, from/to officer and branch, effective date and full history
- [ ] FR-INS-004: while the old officer's device has unsynced receipts the transfer waits; blocking the device (device-loss procedure, 14.8) lets it proceed
- [ ] institution.PortfolioTransferred is saved with the transfer state change in one transaction
- [ ] Acknowledgements from customer-origination, loan-servicing and collections are recorded; duplicate acks are idempotent; the transfer completes only after all three
- [ ] The workflow ID is deterministic from the transfer id; starting it twice is a no-op
- [ ] Centres' assigned officer and branch are updated and institution.CentreChanged emitted on completion
- [ ] Idempotency-Key on start and ack; RLS test on transfer tables; tests named after FR-INS-004
