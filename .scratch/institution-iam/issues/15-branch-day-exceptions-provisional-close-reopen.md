# 15: Branch-day exception classification, provisional close and reopen

**Requirements:** FR-INS-032, FR-INS-033, FR-INS-034

**What to build:** Close-readiness findings are classed operational or financial. Operational ones allow a normal close and are carried forward with an owner; financial ones block it. A manager may instead request a provisional close, which an approver independent of the branch decides through a maker-checker task and which keeps the exception visible with owner and ageing. A closed day can be reopened only with finance-lead approval and a reason, and everything posted while reopened is flagged in the audit trail.

**Blocked by:** #12 Generic MakerChecker approval tasks with deterministic workflow IDs; #14 Branch day open and normal close with close-readiness checks; exceptions-recon#01 Publish the exceptions-recon contract

**Status:** ready-for-agent

- [ ] FR-INS-032: operational exceptions (device not synced with no cash difference, pending approval with no money effect) allow a normal close and are carried forward with a named owner
- [ ] FR-INS-032: financial exceptions (cash difference, receipt without matching cash, unexplained transaction evidence) block a normal close
- [ ] Acceptance (FR-INS-032): Given officer O handed over TZS 40,000 against TZS 50,000 of validated receipts, when the manager attempts a normal close, then close is refused with FINANCIAL_EXCEPTION_OPEN, a custody-difference exception of TZS 10,000 exists against O, and the borrowers' receipts stand in full
- [ ] FR-INS-033: provisional close requires approval by a finance lead or regional manager independent of the branch, within the MFI's threshold (from rule engine, key and version recorded); a branch-internal approver is refused
- [ ] FR-INS-033: on approval the day becomes provisionally_closed, institution.BranchDayProvisionallyClosed is emitted with carried exceptions, and each exception keeps a named owner and ageing
- [ ] FR-INS-033: an exception marked critical blocks month-end close (raised via exception.Raised with blocks-close set); exceptions.StatusChanged from exceptions-recon updates the carried exception through the inbox
- [ ] FR-INS-034: reopening a closed day needs finance-lead approval and a reason; status becomes reopened and then closed again per §16.5
- [ ] FR-INS-034: transactions posted while the day is reopened are flagged in the audit trail
- [ ] Open question: postings happen in finance, collections and loan-servicing, and the catalogue has no BranchDayReopened event. How do they learn a day is reopened so they can flag their postings (new event via change request, or BranchDayOpened with a reopened flag)?
- [ ] Tests named after FR-INS-032, 033, 034
