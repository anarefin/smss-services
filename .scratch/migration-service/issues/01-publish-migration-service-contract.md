# 01: Publish the migration-service contract (OpenAPI, events, reporting view)

**Requirements:** None (contract publication; every SPEC ID is owned by a later ticket)

**What to build:** CONTRACTS.md lists no API for migration-service, so derive the endpoints from the SPEC and publish them through a `contracts/migration-service/CC-NNN-...` branch before implementation, so web-workspace (the migration screens) and institution-iam (onboarding gates) can code against stubs. Covers template download, staging load batches, validation reports, book-rebuilding adjustments and their review, MFI approval and promotion, balance-confirmation campaigns, dress rehearsal and cutover checklist, plus the events every service publishes.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI 3.1 under the service base path declares the derived endpoints; every state-changing POST/PATCH requires `Idempotency-Key`; errors are RFC 9457 problem+json with the stable codes listed in the file.
- [ ] JSON Schemas (§18.3 envelope) for the events it publishes: exception.Raised / exception.Resolved (D-04), platform.UsageReported (D-23); audit via audit_outbox (D-03) is referenced, not redefined.
- [ ] `reporting-view.yaml` lists stable columns for load batches, validation results, adjustments and cutover status (D-09).
- [ ] CONTRACTS.md, CONTRACTS-INDEX.md and a new `### CC-NNN` ledger section with one PENDING line per consumer (web-workspace, institution-iam, exceptions-recon) are updated in the same branch and merged to main before any code that uses them.
- [ ] Open question / change request: no contract exists for (a) how migration-service tells institution-iam that onboarding stage 3–4 gates are met (validation clean, liabilities tie-out, reconciliation results for the FR-PLT-021 certificate), (b) sending a balance-confirmation SMS (notifications publishes no API), or (c) receiving the borrower's SMS reply keyword. Raise change requests in CHANGE-REQUESTS.md naming institution-iam, notifications and integration-hub rather than inventing endpoints.
