# 05: Monthly and on-demand portfolio reports

**Requirements:** RPT-P05, RPT-P06, RPT-P07, RPT-P08, RPT-P09, RPT-P10

**What to build:** Using the catalogue framework, a user runs the remaining credit-portfolio reports: restructured loans, write-offs and recoveries, sectoral and geographical lending, loan-size distribution, collateral register and disposals, and the application pipeline with processing time against policy target and refusals by reason.

**Blocked by:** #04 Report catalogue framework and daily portfolio reports

**Status:** ready-for-agent

- [ ] RPT-P05: restructured loans register, monthly, showing schedule versions
- [ ] RPT-P06: write-offs and recoveries, monthly
- [ ] RPT-P07: sectoral and geographical lending analysis, monthly
- [ ] RPT-P08: loan-size distribution, monthly; band boundaries come from configuration, not code
- [ ] RPT-P09: collateral register and disposals, on demand, including disposal proceeds, costs and refund to borrower
- [ ] RPT-P10: pipeline of applications by stage, processing time vs policy target (target read from the rule engine with rule key and version shown in the header) and refusals by reason, daily
- [ ] All carry the §20 header, filters and XLSX/CSV/PDF export
- [ ] Golden-vector tests named after each RPT ID
