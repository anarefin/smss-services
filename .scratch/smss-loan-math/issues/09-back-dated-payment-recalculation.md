# 09: Back-dated payment recalculation (roll back, replay, adjustment deltas)

**Requirements:** §15.3

**What to build:** When loan-servicing receives a payment whose value date V is before the loan's last processed date, it hands the library the loan's event history and the new payment; the library rolls state back to V, applies the payment, re-runs each day from V to today (accrual, penalties, DPD), compares with what was posted, and returns only the differences as adjustments dated today with value date V. The library never edits past results. Released as a minor version with vectors.

**Blocked by:** #03 Daily accrual with due-date true-up; #04 Days past due (DPD) with unpaid tolerance; #08 Penalty charging and repayment allocation waterfall (pure functions)

**Status:** ready-for-agent

- [ ] Given a payment with value date V earlier than the last processed date, when recalculation runs, then the output is a list of adjustment amounts per component (interest accrued, penalties, principal/interest due) with posting date = today and value date = V, plus the recomputed DPD for each affected day.
- [ ] Given a payment whose value date is on or after the last processed date, then no recalculation occurs and an empty adjustment set is returned.
- [ ] Previously posted amounts are inputs only; the result never restates or replaces them (reverse-and-replace is done by loan-servicing with the deltas).
- [ ] Value date, posting date and accounting period are kept separate in the output.
- [ ] Penalties and payment application use #08 Penalty charging and repayment allocation; the caller passes penalty parameters and allocation order (G7).
- [ ] Golden vectors (e.g. TV-BDR-*) for a payment back-dated across an instalment due date and across a month-end are added to the JSON bundle.
- [ ] 100 % branch coverage on this capability.
