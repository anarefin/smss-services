# 01: Publish the sector-reports contract

**Requirements:** None directly (contract for every requirement owned by this package)

**What to build:** Publish the sector-reports contract on a `contracts/sector-reports/CC-NNN-...` branch: the OpenAPI for MFI opt-in per indicator set and for querying and exporting the monthly RPT-S01–S10 sector indicators, the reporting view (stable column list) for its own tables, and the list of reporting-store facts it reads. Merge to `main` before any dependent code.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI published for: recording and withdrawing an MFI's written opt-in per indicator set (with evidence document ref); listing indicator sets; querying RPT-S01–S10 for a month with export
- [ ] Every state-changing POST/PATCH declares a required `Idempotency-Key`; errors are RFC 9457 problem+json with a stable code catalogue (including a suppression/insufficient-group code)
- [ ] exception.Raised / exception.Resolved, platform.UsageReported and audit records referenced from smss-chassis, not redefined
- [ ] Reporting view for this package's own tables (opt-in register) published and marked backward-compatible (D-09)
- [ ] Consumed inputs listed: reporting-store facts from compliance-reporting (D-09), documents (opt-in evidence), rule-engine (thresholds), exceptions-recon
- [ ] CONTRACTS-INDEX row(s) and a `### CC-NNN` ledger section with a PENDING line per consumer (web-workspace, compliance-reporting projector)
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
