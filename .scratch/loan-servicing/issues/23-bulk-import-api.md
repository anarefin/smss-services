# 23: Bulk import of loans, collateral and liabilities for migration

**Requirements:** None from SPEC (decision addition D-18)

**What to build:** migration-service promotes legacy data only through loan-servicing's bulk-import API. Loans can be imported in history mode (rebuilt from transactions) or balance mode (opening balances), plus collateral and customer liabilities, each with a dry-run that validates and reports without writing and a commit that writes atomically.

**Blocked by:** #09 Immutable schedule versions and reschedule (due dates only); #13 Customer liability accounts, overpayments and LC-04 block; #14 Collateral register and collateral state machine

**Status:** ready-for-agent

- [ ] D-18: Dry-run validates every row and returns a per-row report with stable error codes, writing nothing.
- [ ] D-18: Commit (Idempotency-Key required) writes all rows for the tenant in one batch; a replay with the same key does not duplicate.
- [ ] History mode rebuilds schedule and transactions; balance mode creates opening balances with a schedule version cause marking migration.
- [ ] Imported tables obey RLS; cross-MFI isolation test; ≥90 % line coverage on service package.
