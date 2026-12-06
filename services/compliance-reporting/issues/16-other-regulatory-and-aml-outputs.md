# 16: Event-driven regulatory outputs, published rates and AML summaries

**Requirements:** RPT-R08, RPT-R09, RPT-R10, RPT-C04

**What to build:** Catalogue entries for the remaining regulatory outputs: STR and AML reports, governance and institutional change submissions, quarterly published rates and fees, and the monthly AML alerts and cases summary visible to the MLRO only.

**Blocked by:** #14 Corrections and supersession of submitted returns; aml#01 Publish the aml contract: screening, risk, eligibility flag, MLRO case and STR APIs; customer-origination#01 Publish the customer-origination contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] RPT-R08: STR and AML reports listed from the AML case facts in the reporting store, event-driven
- [ ] RPT-R09: governance and institutional change submissions from institution records, event-driven, through the return lifecycle
- [ ] RPT-R10: quarterly published rates and fees from product versions
- [ ] RPT-C04: AML alerts and cases summary, monthly; only users with the MLRO role can run or export it (403 problem+json with a stable code for others; tipping-off control)
- [ ] RPT-R08 is a listing/summary only; STR filing stays in aml (G5).
- [ ] AML figures come only from aml's reporting view (aggregate columns) (G5).
- [ ] Tests named after each RPT ID
