# 04: Report catalogue framework and daily portfolio reports

**Requirements:** RPT-P01, RPT-P02, RPT-P03, RPT-P04

**What to build:** A user can run any catalogue report from the reporting store, filter it by branch, region, officer and product, and export it to XLSX, CSV and PDF. Every report carries reporting period or as-of date, MFI identifier, generation time, rule versions used, approval status (for regulatory outputs) and version history. The tracer reports are the daily portfolio set: portfolio outstanding, PAR 1/30/60/90 with trend, arrears ageing with due-vs-collected, and the disbursements and repayments register.

**Blocked by:** #03 Reporting store and CDC-fed reporting projector

**Status:** ready-for-agent

- [ ] Every report output has the §20 header fields: period or as-of date, MFI identifier, generation time, rule versions used, approval status (regulatory only) and version history
- [ ] Filters by branch, region, officer and product work on every report; export to XLSX, CSV and PDF produces the same figures
- [ ] RPT-P01: portfolio outstanding by product, branch, officer, sector, gender and region, daily
- [ ] RPT-P02: PAR 1 / 30 / 60 / 90 and trend, daily, with the month-end figure flagged as official (from the month-end snapshot)
- [ ] RPT-P03: arrears ageing and due-vs-collected repayment rate, daily
- [ ] RPT-P04: disbursements and repayments register, daily
- [ ] Reports read only from the reporting store; a user of MFI A cannot run a report over MFI B (cross-MFI isolation test)
- [ ] Each export writes an audit record through the audit outbox (D-03)
- [ ] Golden-vector tests per report against a seeded reporting store; tests named after the RPT IDs
