# 01: Publish the compliance-reporting contract

**Requirements:** None directly (contract for every requirement owned by this package)

**What to build:** Publish the compliance-reporting contract on a `contracts/compliance-reporting/CC-NNN-...` branch so consumers can stub it before any implementation lands. It covers the OpenAPI for regulatory profiles and calendar, return lifecycle, CRB files and disputes, complaints register, conduct dashboard, audit findings, board pack and report catalogue/export; the JSON Schemas for every event this package publishes; and the reporting view (stable column list) for the reporting projector. Merge to `main` before any code that depends on it.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI published for: regulatory profiles and reporting calendar; return instances (generate, validate, review, request approval, submit, record manual acknowledgement, correct/supersede); CRB files, record errors and disputes; complaints (capture, acknowledge, assign, decide, resolve, close, escalate); conduct alerts; audit findings; board pack; report catalogue run/export (XLSX, CSV, PDF)
- [ ] Every state-changing POST/PATCH declares a required `Idempotency-Key` header; every error response is RFC 9457 problem+json with a stable error code catalogue
- [ ] Event JSON Schemas published in the §18.3 envelope for compliance.ComplaintOpened, ComplaintResolved, ComplaintAcknowledged, ComplaintDecided (D-01, D-07, D-21) and compliance.ReturnReady / ReturnSubmitted / FileRejected (listed in the CONTRACTS-INDEX §18.4 catalogue, consumers audit and notifications)
- [ ] exception.Raised / exception.Resolved, platform.UsageReported and audit records referenced from the smss-chassis definitions, not redefined (D-03, D-04, D-23)
- [ ] Reporting view for this package's own schema published (complaints, returns, CRB files, audit findings columns) and marked backward-compatible (D-09)
- [ ] Consumed contracts listed with their owner and version: loan-servicing, customer-origination, collections, finance, integration-hub (RegulatorySubmission, CreditBureauFile ports and hub.* events), institution-iam (POST /tasks, institution.TaskDecided), documents, rule-engine, exceptions-recon
- [ ] CONTRACTS-INDEX row(s) and a new `### CC-NNN` ledger section with one PENDING line per consumer (collections, customer-origination, loan-servicing, notifications, audit, exceptions-recon, institution-iam, sector-reports, web-workspace)
- [ ] Contract publishes compliance.ReturnReady, ReturnSubmitted and FileRejected as in CONTRACTS-INDEX (G5); the CONTRACTS.md omission is reported to the architecture owner.
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
