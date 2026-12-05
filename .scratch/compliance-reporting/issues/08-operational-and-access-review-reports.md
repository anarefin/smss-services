# 08: Operational reports and user access review

**Requirements:** RPT-O01, RPT-O02, RPT-O03, RPT-O04, RPT-C07

**What to build:** Branch and operations managers run officer productivity, DFA device sync status with unsynced items, officer custody balances and differences, and centre meeting attendance with financial education delivered; compliance runs the quarterly user access review.

**Blocked by:** #04 Report catalogue framework and daily portfolio reports; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] RPT-O01: officer productivity (clients, loans, collections, meetings attended), daily
- [ ] RPT-O02: DFA device sync status and unsynced items, real time (reads the latest projected state; staleness shown in the header)
- [ ] RPT-O03: officer custody balances and differences, daily
- [ ] RPT-O04: centre meeting attendance and financial education delivered, monthly
- [ ] RPT-C07: user access review, quarterly
- [ ] All carry the §20 header, filters and XLSX/CSV/PDF export; tests named after each RPT ID
