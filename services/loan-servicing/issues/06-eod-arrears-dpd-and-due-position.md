# 06: End-of-day DPD, arrears transitions and daily due position

**Requirements:** FR-LSV-030, FR-LSV-031, FR-LSV-034

**What to build:** At end of day, after all same-day receipts, loan-servicing recalculates days past due for every open loan, moves loans between `active` and `in_arrears`, emits InstalmentOverdue the first time DPD reaches 1 and ArrearsCleared when arrears are fully paid. The same run emits the per-branch DuePositionCalculated batch for collections (D-07) and InstalmentDueSoon at T-1 for notifications (D-01).

**Blocked by:** #04 Repayment allocation in strict order (including partial payments); smss-loan-math#04 Days past due (DPD) with unpaid tolerance

**Status:** ready-for-agent

- [ ] FR-LSV-030: DPD = max(0, as-of date − due date of oldest instalment with unpaid amount > τ), with τ from rule engine (TZS 0 [Default], rule key + version recorded); computed after all same-day receipts.
- [ ] FR-LSV-030: Given an interest-only instalment is missed, when EOD runs, then the whole loan is in arrears (BR-LSV-005).
- [ ] FR-LSV-031: Given DPD becomes 1 for the first time, when EOD runs, then the loan moves active → in_arrears and InstalmentOverdue (DPD, amount overdue) is emitted once; later days do not re-emit.
- [ ] FR-LSV-034: Given arrears are fully paid, then the loan returns to `active` (from in_arrears or in_recovery) and ArrearsCleared is emitted.
- [ ] Schedule line statuses move future → due → overdue as dates pass.
- [ ] D-07: one DuePositionCalculated per branch per business date (due today, arrears, payoff, last payment, next 7 days, flags); D-01: InstalmentDueSoon emitted the day before each due date.
- [ ] State change and outbox row in the same transaction; EOD rerun is idempotent; tests named after requirement IDs; ≥90 % line coverage on service package.
