# 09: Immutable schedule versions and reschedule (due dates only)

**Requirements:** FR-LSV-004, FR-LSV-040

**What to build:** Schedules become immutable: any change creates a new schedule version linked to its cause, and the old version is kept. The first cause wired end to end is reschedule: a request to change due dates only (e.g. meeting day change), approved by a branch manager, produces a new version with the same amounts and total cost.

**Blocked by:** #03 Loan activation from payout, first schedule and loan view; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-LSV-004: Given a generated schedule, any attempt to change it in place is impossible; changes create version n+1 with cause (reschedule, restructure, back-dated payment recalculation) and the prior version remains readable.
- [ ] FR-LSV-040: A reschedule command (Idempotency-Key required) creates a branch-manager approval task (D-24); on approval, a new version is created with new due dates (rolled by the business calendar) and identical amounts and total cost; any change to amounts is rejected with a stable problem code.
- [ ] Schedule view returns the current version and lists prior versions with causes.
- [ ] New version and outbox/audit rows are saved in one transaction; tests named after requirement IDs; ≥90 % line coverage on service package.
