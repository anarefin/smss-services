# 11: Daily reconciliation controls and critical breaks

**Requirements:** FR-FIN-022, FR-FIN-023

**What to build:** Each day finance runs the reconciliation controls and records pass or fail for each. Subledger totals come from events and APIs, never from other schemas. A critical break raises a critical `exception.Raised` that blocks month-end close. Other failing items may stay open only as approved items listed in the close pack.

**Blocked by:** #10 Statement import and auto-matching; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); exceptions-recon#01 Publish the exceptions-recon contract; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-FIN-022: A daily run produces one pass/fail record each for: loan subledger vs GL loans receivable by class; interest receivable subledger vs GL; customer liabilities subledger vs GL liability; segregated collateral bank balance vs collateral liabilities; each bank and wallet book balance vs statement; officer custody vs cash in transit; suspense ageing
- [ ] FR-FIN-023: Given loan subledger ≠ GL control, or segregated bank ≠ customer liabilities, or a branch cash difference open under a provisional close, when the control runs, then a critical exception is raised (outbox, same transaction) and marked as blocking close
- [ ] FR-FIN-023: Given a non-critical failing item, when it is approved via institution-iam task, then it is listed for the close pack and does not block close
- [ ] Control result table has `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] Rerunning a day's controls is idempotent (one result per control per day, latest run wins with history kept)
- [ ] Tests named after FR-FIN-022 and FR-FIN-023; ≥90 % line coverage on the service package
- [ ] Open question: where the loan and customer-liability subledger totals come from (event-built local totals vs a loan-servicing API); confirm with loan-servicing contract
