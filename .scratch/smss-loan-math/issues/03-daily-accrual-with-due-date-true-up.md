# 03: Daily accrual with due-date true-up

**Requirements:** §15.2

**What to build:** loan-servicing's end-of-day job (and back-dated recalculation) asks the library for one day's interest accrual on a loan and for the amount to post; the library keeps accrued interest at 6 decimal places, returns the posted amount rounded to the shilling, and on an instalment's due date returns the true-up that makes accrued interest equal that instalment's scheduled interest. Released as a minor version with accrual vectors in the bundle.

**Blocked by:** #02 Schedule generation (reducing balance: annuity, equal principal, actual/365, financed fees)

**Status:** ready-for-agent

- [ ] Daily accrual = outstanding principal × R ÷ 365, held at 6 decimal places per loan.
- [ ] Posted accrual amounts are rounded half-up to whole shillings; the unposted residue is carried forward, not lost.
- [ ] Given a loan from TV-SCH-01, when accruals are run day by day up to the due date of instalment k, then cumulative accrued interest at that due date equals the scheduled interest of instalment k exactly (true-up posted on the due date).
- [ ] Given a loan classified Loss or written off (FR-LSV-010), when accrual is requested, then the accrual is zero and the result states why.
- [ ] Golden vectors (e.g. TV-ACC-*) for a 30-day and a 31-day month, a February, and a Loss stop are added to the JSON bundle.
- [ ] 100 % branch coverage on this capability.
