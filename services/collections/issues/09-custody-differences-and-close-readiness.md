# 09: Custody differences and branch-day close readiness

**Requirements:** FR-COL-022

**What to build:** When cash handed over differs from the officer's receipts, collections opens a custody exception against the officer with amount, owner and ageing, emits CustodyDifference to finance and exceptions-recon, and never touches any borrower's loan. institution-iam can ask, on a branch-day close attempt, whether the branch is ready (D-20): outstanding hand-overs, deposits, unapproved receipts, unsynced devices and custody differences, each classed financial or operational.

**Blocked by:** #08 Officer cash custody, limit and hand-over; exceptions-recon#01 Publish the exceptions-recon contract

**Status:** ready-for-agent

- [ ] FR-COL-022: Given receipts totalling X and a hand-over of Y ≠ X, when the hand-over is recorded, then a custody exception (amount X − Y, officer, owner, ageing) is created, CustodyDifference (amount, officer) is emitted in the same transaction, `exception.Raised` is published, and no loan, receipt or PaymentReceived is affected.
- [ ] Resolution of the custody exception (via exceptions.StatusChanged) publishes `exception.Resolved`; posting to staff-receivable or cash-shortage is left to finance.
- [ ] Close-readiness endpoint for a branch and date returns hand-overs, deposits, unapproved receipts, unsynced devices and custody differences, each classed financial or operational; it is read-only and tenant-scoped.
- [ ] institution.BranchDayOpened / Closed / ProvisionallyClosed are consumed and recorded so receipts after close are dated to the correct branch day.
- [ ] Cross-MFI isolation test on the close-readiness endpoint; RLS test for any new table; tests named after FR-COL-022.
