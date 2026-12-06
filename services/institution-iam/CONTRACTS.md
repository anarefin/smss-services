# institution-iam – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| POST /branch-days/{date}:open, :close, :provisional-close | Branch day |

Base path: `/api/institution-iam/v1/...`. The SRS lists **key** endpoints only; the full OpenAPI 3.1 description, derived from SPEC.md and the decisions, is published at `services/institution-iam/contracts/openapi.yaml` (CC-003).

## Published contract files (CC-003)

| File | Content |
|---|---|
| `contracts/openapi.yaml` | OpenAPI 3.1, every endpoint below; problem-code catalogue in `components.x-problem-codes`, per-operation codes in `x-problem-codes` |
| `contracts/events/*.json` | One JSON Schema 2020-12 per published event, refining the §18.3 envelope (`smss-chassis/events/EventEnvelope.json`) |
| `contracts/reporting-view.yaml` | Stable column list of the `institution_iam` tables for the reporting projector (D-09), `view_version: 1` |

### Endpoints derived from SPEC.md (CC-003)

All under `/api/institution-iam/v1`. Every POST/PATCH requires `Idempotency-Key`; errors are RFC 9457 problem+json with stable codes; lists are cursor-paginated (`?limit&cursor`, `{items, next_cursor}`); `mfi_id` is read-only and comes from the token for MFI-scoped endpoints.

| Area | Endpoints | Requirements |
|---|---|---|
| MFI register | POST /mfi-register/imports; GET /mfi-register/imports/{id}; GET /mfi-register/entries, /mfi-register/entries/{id} | FR-PLT-001 |
| Admission | POST /mfis; GET /mfis, /mfis/{mfiId} | FR-PLT-002–004 |
| Tenant directory | GET /tenant-directory (list, `min_level`, `service`, `status`, `updated_since`); GET /tenant-directory/{mfiId} (status, posting_allowed, placement for the calling service); GET /tenant-directory/{mfiId}/placement-history | FR-PLT-003, FR-PLT-010, CR #1, CR #12, G3 |
| Onboarding and certification | GET /mfis/{mfiId}/onboarding; POST /mfis/{mfiId}/onboarding/stages/{stage}/items/{itemKey}:complete; POST /mfis/{mfiId}/onboarding:advance; GET /mfis/{mfiId}/opening-balance-certificate; POST …/opening-balance-certificate/shortfall-remediation; POST …/opening-balance-certificate:sign | §5.3, FR-PLT-020–022, FR-SHR-030 |
| Suspension, take-over, exit, tenancy move | POST /mfis/{mfiId}:suspend, :lift-suspension; POST/GET /mfis/{mfiId}/takeovers; POST/GET /mfis/{mfiId}/exit; POST /mfis/{mfiId}/exit:confirm-receipt; POST/GET /mfis/{mfiId}/tenancy-moves; GET …/tenancy-moves/{moveId} | FR-PLT-030–032, FR-PLT-013 |
| Reference data | GET/POST /reference-data/{table}; PATCH /reference-data/{table}/{code} | FR-PLT-014 |
| Calendar | GET/POST /calendar/holidays; PATCH /calendar/holidays/{id}; GET/POST /branches/{branchId}/closures; GET /calendar/working-days/{date}; GET /calendar/roll | FR-INS-020, FR-INS-021 |
| MFI profile | GET/PATCH /profile | FR-INS-001 |
| Organisation tree | GET/POST /regions, GET/PATCH /regions/{id}; GET/POST /branches, GET/PATCH /branches/{id}, POST /branches/{id}:relocate, :close; GET/POST /centres, GET/PATCH /centres/{id} | FR-INS-002, FR-INS-003 |
| Staff | GET/POST /staff, GET/PATCH /staff/{id}, POST /staff/{id}:deactivate | FR-INS-010, FR-SHR-020, FR-SHR-023 |
| Governance | GET/POST /governance/persons, GET/PATCH /governance/persons/{id}; GET/POST /governance/auditor-engagements, GET/PATCH …/{id}; GET /governance/alerts | FR-INS-011 |
| Lending policy | GET/POST /lending-policies; GET /lending-policies/in-force; GET /lending-policies/{id} | FR-INS-012 |
| BoT submissions | GET/POST /bot-submissions, GET/PATCH /bot-submissions/{id}, POST …/{id}:submit, :record-decision | FR-INS-013 |
| Branch day | GET /branch-days, GET /branch-days/{date}?branch_id=; POST /branch-days/{date}:open, :close, :provisional-close, :reopen; GET /branch-day-exceptions | FR-INS-030–035 |
| Devices | GET /devices, GET /devices/{id} (plus the D-11 endpoints below) | D-11 |
| Approval tasks | GET /tasks, GET /tasks/{id}; GET/POST /delegations, POST /delegations/{id}:revoke (plus the D-24 endpoints below) | FR-SHR-030, FR-SHR-031 |
| Portfolio transfers | GET /portfolio-transfers, GET /portfolio-transfers/{id} (plus the D-22 endpoints below) | FR-INS-004 |
| Access review | GET /access-reviews, /access-reviews/{period}, /access-reviews/{period}/users | FR-SHR-024 |
| Usage | GET /usage-statements, /usage-statements/{month}; GET/POST /usage-pricing | FR-PLT-040, D-23 |

List and search endpoints (G8) are derived from SPEC.md: the web-workspace#01 screen map is not published yet. Screens that need more get them by a change request and a later CC.

## Events this package publishes

| Event | Consumers | Key payload |
|---|---|---|
| institution.BranchDayOpened / Closed / ProvisionallyClosed | finance, collections | branch, date, exceptions |
| institution.MfiStatusChanged | every service through the smss-chassis MFI status guard (G3, smss-chassis#17) | status (active / suspended / under_management / read_only / exited), lifecycle status, posting_allowed, effective time, reason code |
| institution.TenantPlacementChanged | every service through the smss-chassis tenant directory cache (CR #1) | level, cluster, database, schema suffix, per-service schemas, effective from, reason |

Published as JSON Schemas in `services/institution-iam/contracts/events/` using the §18.3 envelope (CC-003): `BranchDayOpened.json`, `BranchDayClosed.json`, `BranchDayProvisionallyClosed.json`, `DeviceEnrolled.json`, `DeviceBlocked.json`, `CentreChanged.json`, `PortfolioTransferred.json`, `TaskDecided.json`, `MfiStatusChanged.json`, `TenantPlacementChanged.json`. `exception.Raised` / `exception.Resolved` and `platform.UsageReported` use the smss-chassis schemas.

## Events this package consumes

None in the §18.4 catalogue.

## Synchronous dependencies (calls out)

- rule-engine `POST /evaluate` (BR-INS-*)
- documents (opening-balance certificate PDF, BoT submission letters)
- integration-hub (generate simulator wallets, paybill, bank accounts, credentials, sender ID at onboarding stage 2)
- Keycloak admin API (realm, organisations, users, sessions)
- Temporal (MfiOnboarding, TenancyMove, MakerChecker workflows)

## Contract additions from DECISIONS.md (binding)

### APIs you now also provide

| Method and path | Purpose | Called by | Decision |
|---|---|---|---|
| POST /imports/{entity}?mode=dry-run|commit | Branches, centres, staff | migration-service | D-18 |
| POST /devices/enrolment-codes; POST /devices:register; POST /devices/{id}:block | DFA device identity, binding, revocation | web-workspace, dfa-mobile | D-11 |
| POST /tasks; GET /tasks/inbox; POST /tasks/{id}:decide | Generic maker-checker tasks and the single inbox | all business services, web-workspace | D-24 |
| POST /portfolio-transfers; POST /portfolio-transfers/{id}:ack | Start a transfer; owners acknowledge it was applied | web-workspace; customer-origination, loan-servicing, collections | D-22 |

### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| institution.DeviceEnrolled | collections | device, user, public key, app version | D-11 |
| institution.DeviceBlocked | collections | device, reason, blocked at | D-11 |
| institution.CentreChanged | collections, customer-origination | centre, branch, officer, meeting schedule | D-12 |
| institution.PortfolioTransferred | customer-origination, loan-servicing, collections | transfer id, centres, from/to officer and branch, effective date | D-22 |
| institution.TaskDecided | customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, rule-engine | task, business key, decision, approver, comment | D-24 |
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| exceptions.StatusChanged | exceptions-recon | exception, status, severity, blocks close | D-04 |
| platform.UsageReported | every service | mfi, meter, quantity, date, tariff profile | D-23 |

### Additional synchronous calls

- collections `GET /branch-days/{branchId}/{date}/close-readiness` (D-20) and `GET /officers/{id}/pending-sync` (D-22)

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/institution-iam/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.

## Open items (CC-003)

- **No BranchDayReopened event.** `POST /branch-days/{date}:reopen` is published, but the catalogue has no reopen event and none is invented here (OPEN-QUESTIONS, institution-iam#15). Until it is decided, `institution.BranchDayClosed` carries `after_reopen` on the close that ends a reopened period. Finance, collections and loan-servicing flag postings made while a day is reopened only once a reopen event (or a `reopened` flag on BranchDayOpened) is agreed by change request and a later CC.
- **Proposals, not decisions (G1, G3, G8).** Three parts of this contract rest on proposals in `.scratch/DECISIONS-PROPOSED.md`, not on DECISIONS.md: G1 (platform-wide tables without `mfi_id`: the holiday calendar and the MFI register), G3 (the `OperatingStatus` mapping and `posting_allowed`, carried by `institution.MfiStatusChanged` and the tenant directory) and G8 (cursor-paginated list/search endpoints for web-workspace screens). Each needs a DECISIONS.md entry by the architecture owner; this contract branch cannot edit DECISIONS.md. If a decision differs, the contract changes by a later CC.
- **Screen map (G8).** List/search endpoints are derived from SPEC.md because web-workspace#01 has not published its screen map; they are checked against it once it exists.
- **Exit export and tenancy-move copy** (institution-iam#20, #21): the endpoints that start and track them are published; which contract produces each service's export and data copy is still open.
