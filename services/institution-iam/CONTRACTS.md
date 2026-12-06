# institution-iam – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| POST /branch-days/{date}:open, :close, :provisional-close | Branch day |

Base path: `/api/institution-iam/v1/...`. The SRS lists **key** endpoints only; derive the rest from SPEC.md and publish the full OpenAPI 3.1 file at `services/institution-iam/contracts/openapi.yaml` before implementation.

## Events this package publishes

| Event | Consumers | Key payload |
|---|---|---|
| institution.BranchDayOpened / Closed / ProvisionallyClosed | finance, collections | branch, date, exceptions |

Publish one JSON Schema per event at `services/institution-iam/contracts/events/` using the §18.3 envelope.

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
