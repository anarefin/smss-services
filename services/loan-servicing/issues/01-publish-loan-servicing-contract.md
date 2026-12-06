# 01: Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Requirements:** None directly (contract surface for every FR-LSV and FR-SHR requirement; decision additions D-01, D-03, D-04, D-07, D-08, D-10, D-13, D-18, D-22, D-23)

**What to build:** Consumers (finance, collections, notifications, compliance-reporting, customer-origination, aml, migration-service, web-workspace) need a stable, merged contract before any loan-servicing code exists. Publish the full OpenAPI 3.1 for the loan-servicing base path, one JSON Schema per published event using the §18.3 envelope, and the reporting view, through the contract-change branch flow so consumers can build against stubs.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] Work is done in a `contracts/loan-servicing/CC-NNN-...` branch that merges to `main` before any implementation ticket; a `### CC-NNN` ledger section lists one `PENDING` line per consumer service, and the contracts index is updated.
- [ ] OpenAPI covers the loan view (loan, schedule, transactions), payoff quote by date, maker-checker commands (reschedule, restructure, write-off, waive, payment reversal), statements by month, settlement declaration, collateral register and disposal, customer liability accounts and movements, insurance setup and claims, and bulk import with dry-run and commit modes (D-18).
- [ ] Every state-changing POST/PATCH declares a required Idempotency-Key header; every error response is RFC 9457 problem+json with a stable error code catalogue.
- [ ] Event schemas exist for every §18.4 loan event (LoanActivated, InterestAccrued, FeeCharged, RepaymentAllocated, RepaymentReversed, InstalmentOverdue, ArrearsCleared, LoanRestructured, LoanClassifiedMonthEnd, LoanWrittenOff, LoanClosed with performance summary, CollateralReleaseDue) and every decision-added event (InstalmentDueSoon, StatementGenerated, CollateralReleased, DuePositionCalculated, DeathRecorded, LiabilityMovement, RecoveryReceived, CollateralDisposalSettled, FeeWaived, the six Insurance* events).
- [ ] Money fields are decimal strings/NUMERIC(18,2) semantics, never floating point; value date, posting date and accounting period are separate fields.
- [ ] Decisions carry the rule key and version used (rule-engine evaluations) wherever a rule-driven value appears in a payload.
- [ ] Reporting view publishes a stable, backward-compatible column list for loans, schedule lines, transactions, month snapshots, collateral and liabilities.
- [ ] Contract lint passes and example payloads validate against each schema.
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
