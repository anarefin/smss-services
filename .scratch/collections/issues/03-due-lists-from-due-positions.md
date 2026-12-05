# 03: Due lists built from loan due positions

**Requirements:** FR-COL-001

**What to build:** When a loan activates and after every end-of-day, collections holds a due list per officer, centre and meeting date that a supervisor or officer can query. The list is built from collections' own tables, filled by events: loan.LoanActivated and the daily loan.DuePositionCalculated batch (D-07) for amounts, member/group/centre events for who and where, and death/complaint/restructure events for flags. No call to another service is made to serve a due list.

**Blocked by:** #02 Collections service skeleton on smss-chassis; compliance-reporting#01 Publish the compliance-reporting contract; customer-origination#01 Publish the customer-origination contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-COL-001: Given an active loan and a DuePositionCalculated batch for its branch, when the officer queries due lists for a date, then each row shows member, loan, amount due today, arrears, total to clear arrears, payoff amount, last payment and flags (group default, restructured, death recorded, complaint open), grouped by officer, centre and meeting date.
- [ ] A newly activated loan appears on the due list before the next end-of-day batch (from loan.LoanActivated).
- [ ] Flags update from loan.LoanRestructured, loan.DeathRecorded, compliance.ComplaintOpened / ComplaintResolved; loan.RepaymentAllocated / RepaymentReversed update last payment; loan.LoanClosed and loan.LoanWrittenOff remove or mark the loan.
- [ ] Local projections for members, groups, centres and officer assignment are kept from customer.MemberRegistered / MemberUpdated / MemberReady / GroupChanged and institution.CentreChanged (D-12), with no sensitive fields stored beyond what the due list needs.
- [ ] Reprocessing the same DuePositionCalculated batch is idempotent (inbox) and a later batch replaces the earlier snapshot for that branch and date.
- [ ] Batch ingestion uses a bulk path and meets the branch-size performance target on the Compose stack.
- [ ] Every new table has `mfi_id`, RLS + FORCE and an RLS test; the due-list endpoint passes the cross-MFI isolation test.
- [ ] Tests are named after FR-COL-001; ≥90% line coverage on the service package.
