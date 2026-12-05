# 05: Nightly daily interest accrual per branch

**Requirements:** FR-LSV-010

**What to build:** A nightly end-of-day job accrues daily interest on outstanding principal (reducing balance) for every accruing loan, stores per-loan accrual transactions, and emits one aggregated InterestAccrued event per branch per day with loan-level detail for finance. Accrual stops for loans classified Loss or written off.

**Blocked by:** #03 Loan activation from payout, first schedule and loan view; smss-loan-math#03 Daily accrual with due-date true-up

**Status:** ready-for-agent

- [ ] FR-LSV-010: Given an active loan, when the nightly job runs, then accrual = outstanding principal × R / 365, kept at 6 decimals internally and posted rounded, with true-up so accrued interest at the due date equals scheduled interest.
- [ ] FR-LSV-010: One InterestAccrued event per branch per business date with loan-level detail ref; rerunning the job for the same date posts nothing twice.
- [ ] FR-LSV-010: Accrual stops when the loan is classified Loss or written off ([Default] non-accrual trigger from rule engine, rule key + version recorded; OI-07); after that interest is recognised on cash basis.
- [ ] Batch path meets EOD performance budget using set-based processing; tenant context applied to every connection.
- [ ] RLS test for any new table; tests named after requirement IDs; ≥90 % line coverage on service package.
