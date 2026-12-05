# 03: Loan activation from payout, first schedule and loan view

**Requirements:** FR-LSV-001, FR-LSV-002, FR-LSV-003

**What to build:** When customer-origination confirms a payout, loan-servicing creates the authoritative loan account in `active`, generates schedule version 1 from the payout value date using the approved product version and terms, and emits LoanActivated. Approved product versions are kept locally from ProductVersionApproved. Staff and channels can read the loan, its schedule and its transactions. This is the tracer bullet: payout event in, loan + schedule + disbursement transaction + outbox event out.

**Blocked by:** #02 Service skeleton on smss-chassis (tenant context, RLS baseline, outbox/inbox, health); customer-origination#01 Publish the customer-origination contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved; smss-loan-math#02 Schedule generation (reducing balance: annuity, equal principal, actual/365, financed fees)

**Status:** ready-for-agent

- [ ] FR-LSV-001: Given a PayoutConfirmed event with value date V, when it is consumed, then the loan is `active` with disbursement date V and the schedule is generated from V (not the approval date) using the product version and approved terms.
- [ ] FR-LSV-001: Given a payout date that differs from the KFS-assumed date by more than the threshold (7 days [Default], from rule engine with rule key + version recorded), when the loan activates, then the first instalment date shifts, a revised schedule is produced for the borrower, and total cost never exceeds the disclosed total (otherwise the activation is rejected with a stable problem code and an exception raised).
- [ ] FR-LSV-001: Open question: which event/channel delivers the revised schedule by SMS and print at next visit (no dedicated event in the contract; LoanActivated payload or a new event?).
- [ ] FR-LSV-001: Due dates are rolled using the institution-iam business calendar.
- [ ] FR-LSV-002: LoanActivated (principal, fees deducted, schedule ref) is written to the outbox in the same transaction as the loan; duplicate PayoutConfirmed delivery creates no second loan.
- [ ] FR-LSV-003: Each schedule line holds number, due date, principal/interest/fees due, total due, running paid amounts per component, paid date and status (future, due, paid, partially_paid, overdue, waived); golden vector TV-SCH-01 reproduces exactly.
- [ ] Loan, schedule and transaction views return the loan, schedule lines and disbursement transaction; cross-MFI isolation test passes for each.
- [ ] RLS test for every new table (loan, schedule version, schedule line, loan transaction, product version copy); money is NUMERIC(18,2).
- [ ] Tests named after requirement IDs; ≥90 % line coverage on the service package.
