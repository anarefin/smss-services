# 01: Publish the aml contract: screening, risk, eligibility flag, MLRO case and STR APIs

**Requirements:** None in SPEC.md (contract only; D-02, D-21)

**What to build:** In a services/aml/contracts CC branch, publish the OpenAPI 3.1 file with POST /aml/screenings (synchronous, returns clear / hit_held / review plus a risk rating), GET /aml/members/{id}/risk, GET /aml/members/{id}/eligibility-flag (neutral refer_to_mlro only), the MLRO-only alert, case and STR filing APIs, and the reporting view. customer-origination can then stub screening.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] Screening request/response, risk and eligibility-flag endpoints match D-02 and D-21; the eligibility flag carries no case detail.
- [ ] Case and STR endpoints are documented as MLRO / deputy only; any other caller receives the same response as for a non-existent resource.
- [ ] State-changing calls require Idempotency-Key; problem+json codes documented.
- [ ] Reporting view excludes case and STR existence (tipping-off control).
- [ ] CONTRACTS-INDEX row and a CC ledger section with PENDING lines for customer-origination, web-workspace and compliance-reporting.
- [ ] Contract owns POST /aml/cases/{id}/str per D-25 (G5); the CONTRACTS-INDEX entry under compliance is reported to the architecture owner for correction.
- [ ] Publishes an aml reporting view with only aggregate, non-tipping-off columns for compliance-reporting's RPT-R08 listing (G5).
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
