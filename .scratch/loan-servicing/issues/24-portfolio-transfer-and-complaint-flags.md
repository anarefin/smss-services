# 24: Portfolio transfer application and complaint flags

**Requirements:** None from SPEC (decision additions D-22, D-07/D-21)

**What to build:** When institution-iam transfers centres between officers and branches, loan-servicing reassigns the affected loans with history and acknowledges the transfer. Complaint open/resolve events flag the affected loan so downstream due positions carry the dispute flag.

**Blocked by:** #06 End-of-day DPD, arrears transitions and daily due position; compliance-reporting#01 Publish the compliance-reporting contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] D-22: institution.PortfolioTransferred reassigns officer and branch on affected loans from the effective date, keeping history, then calls the portfolio-transfer acknowledge endpoint; redelivery is a no-op.
- [ ] D-07/D-21: compliance.ComplaintOpened / ComplaintResolved set and clear a complaint flag on the loan, carried in DuePositionCalculated flags.
- [ ] Open question: whether a complaint's disputed amount should suspend penalties or collection on the loan (no behaviour specified).
- [ ] RLS test for any new table; ≥90 % line coverage on service package.
