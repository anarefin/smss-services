# 07: Finance reports – customer liabilities, suspense, funding and branch day

**Requirements:** RPT-F05, RPT-F06, RPT-F07, RPT-F08

**What to build:** A finance user runs the daily customer liabilities vs segregated account report, the suspense and reconciliation items ageing, the monthly borrowings and funding maturity profile, and the daily branch day status and exceptions report.

**Blocked by:** #04 Report catalogue framework and daily portfolio reports; exceptions-recon#01 Publish the exceptions-recon contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] RPT-F05: customer liabilities vs segregated account, daily, using loan.LiabilityMovement facts (receive, refund, transfer, overpayment); difference highlighted
- [ ] RPT-F06: suspense and reconciliation items ageing, daily
- [ ] RPT-F07: borrowings and funding maturity profile, monthly
- [ ] RPT-F08: branch day status and exceptions, daily
- [ ] All carry the §20 header, filters and XLSX/CSV/PDF export; golden-vector tests named after each RPT ID
