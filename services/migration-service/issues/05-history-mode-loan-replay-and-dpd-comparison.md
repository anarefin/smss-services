# 05: History-mode loan replay through smss-loan-math and DPD comparison

**Requirements:** FR-MIG-002, §23.2 DPD

**What to build:** The preferred history mode: the operator loads each loan's terms with its full disbursement and payment history, and migration-service replays it through smss-loan-math to rebuild the schedule and the position at cutover. DPD is recomputed from the migrated schedule against payments for every loan (both modes) and compared with the source arrears; differences are reported.

**Blocked by:** #04 Balance-mode loan load with loan-arithmetic and legacy flat-rate checks; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved; smss-loan-math#02 Schedule generation (reducing balance: annuity, equal principal, actual/365, financed fees); smss-loan-math#03 Daily accrual with due-date true-up; smss-loan-math#04 Days past due (DPD) with unpaid tolerance; smss-loan-math#08 Penalty charging and repayment allocation waterfall (pure functions); smss-loan-math#09 Back-dated payment recalculation (roll back, replay, adjustment deltas)

**Status:** ready-for-agent

- [ ] Given a history-mode loan, when replayed, then the schedule and the outstanding principal, interest and fees at cutover come from smss-loan-math (pinned version recorded on the batch) and match the rebuilt history to the shilling.
- [ ] Rule values used in the replay (rounding unit, tolerance τ) come from the rule engine via POST /evaluate, and the rule key and version are recorded on each loan result.
- [ ] Given any migrated loan, when validated, then DPD is recomputed from the schedule versus payments and every difference from the source arrears is listed in the validation results.
- [ ] Legacy flat-rate loans are not replayed with the reducing-balance generator; they keep their contractual schedule (#04 flag).
- [ ] History replay applies payments and penalties through smss-loan-math penalty/allocation and back-dated recalculation, with the same parameters loan-servicing uses (G7).
- [ ] Tests are named after FR-MIG-002; ≥ 90 % line coverage on the service package.
