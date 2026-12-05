# 14: Branch day open and normal close with close-readiness checks

**Requirements:** FR-INS-030, FR-INS-031, FR-INS-035

**What to build:** A branch manager opens the business day by recording the counted opening vault cash with two signatures, after the system confirms the previous day is closed or provisionally closed. On a close attempt institution-iam calls collections close-readiness (D-20), stores the result with the close record and, when nothing financial is open, closes the day. Opening and closing emit institution.BranchDayOpened and institution.BranchDayClosed (with carried exceptions) for finance and collections.

**Blocked by:** #04 Platform reference data, holiday calendar and working-day roll; #06 MFI profile and organisation tree (regions, branches, centres); collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-INS-030: opening records opening vault cash (NUMERIC money) and two distinct signing users; one signature or the same user twice is refused
- [ ] FR-INS-030: opening is refused with a stable problem+json code when the previous working day is neither closed nor provisionally closed
- [ ] FR-INS-031: a close attempt checks every officer's cash hand-over recorded, vault count entered, teller and vault balances agree, bank deposits recorded, no unapproved receipts, and lists DFA devices with unsynced items, using collections close-readiness, and stores the result with the close record
- [ ] FR-INS-035: closing saves the day as closed and an institution.BranchDayClosed outbox row with the list of carried exceptions in one transaction; opening likewise emits institution.BranchDayOpened
- [ ] Branch day follows §16.5: open → closed; illegal transitions refused
- [ ] Idempotency-Key on open and close; RLS test on branch_day and branch_day_exception tables; tests named after FR-INS-030, 031, 035
