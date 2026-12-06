# exceptions-recon – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

None listed in §18.2. Every service still exposes `/events` (inbox endpoint for the relay) and health/readiness/metrics (NFR-OPS-001). Derive any further endpoints from SPEC.md and publish them before implementation.

## Events this package publishes

None in the §18.4 catalogue.

## Events this package consumes

| Event | Producer | Key payload |
|---|---|---|
| collections.CustodyDifference | collections | amount, officer |

## Synchronous dependencies (calls out)

- notifications (paging finance lead and SSE on-call, FR-SHR-081)

## Contract additions from DECISIONS.md (binding)

### APIs you now also provide

| Method and path | Purpose | Called by | Decision |
|---|---|---|---|
| POST /exceptions; GET /exceptions?...; POST /exceptions/{id}:assign, :resolve | Raise (relay dead-letters, sync callers), list and work exceptions | cdc-relay, web-workspace | D-04 |

### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| exceptions.StatusChanged | finance, institution-iam, raising service | exception, status, severity, blocks close | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| exception.Raised / exception.Resolved | any service (via smss-chassis) | type, severity, source service and record, owner role, SLA | D-04 |
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/exceptions-recon/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
