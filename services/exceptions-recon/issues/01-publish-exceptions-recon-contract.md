# 01: Publish the exceptions-recon contract

**Requirements:** None directly (contract publication; D-04, D-09)

**What to build:** Publish everything other packages need to raise, list and work exceptions before any implementation exists. This is the OpenAPI 3.1 description of raising (relay dead-letters and synchronous callers), listing with filters, assigning and resolving exceptions. It also covers the JSON Schema for `exceptions.StatusChanged` in the §18.3 envelope and the reporting view column list. The change goes through the owner contract-change flow so cdc-relay, finance, institution-iam and web-workspace can code against stubs.

**Blocked by:** smss-chassis#10 exception.Raised / exception.Resolved publisher and out-of-order event handling

**Status:** ready-for-agent

- [ ] OpenAPI 3.1 file covers POST /exceptions, GET /exceptions (filters: type, severity, MFI, branch, status, owner, source service/record, blocks close, ageing/SLA breached), POST /exceptions/{id}:assign and POST /exceptions/{id}:resolve
- [ ] The exception resource carries every FR-SHR-080 attribute: type, severity (critical, financial, operational), MFI, branch, source service and record, owner, created, ageing, SLA, status, resolution, approver, blocks-close flag
- [ ] Every state-changing POST declares a required `Idempotency-Key` header; every error response is RFC 9457 problem+json with a stable code listed in the contract
- [ ] JSON Schema for `exceptions.StatusChanged` (exception, status, severity, blocks close, source service and record) uses the §18.3 envelope and validates sample payloads in a contract test
- [ ] Reporting view column list published and marked backward-compatible (D-09)
- [ ] Delivered in a `contracts/exceptions-recon/CC-NNN-...` branch with a CONTRACT-CHANGES ledger section and one PENDING line per consumer (cdc-relay, finance, institution-iam, web-workspace, and raising services for StatusChanged); CONTRACTS-INDEX updated
- [ ] Endpoints accept only Keycloak client-credentials JWT for service callers (documented security scheme)
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
