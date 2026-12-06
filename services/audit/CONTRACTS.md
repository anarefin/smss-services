# audit – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

None listed in §18.2. Every service still exposes `/events` (inbox endpoint for the relay) and health/readiness/metrics (NFR-OPS-001). Derive any further endpoints from SPEC.md and publish them before implementation.

## Events this package publishes

None in the §18.4 catalogue.

## Events this package consumes

| Event | Producer | Key payload |
|---|---|---|
| customer.MemberReady | customer-origination | member, kyc ref |
| origination.LoanApproved | customer-origination | terms |
| compliance.ReturnReady / ReturnSubmitted / FileRejected | compliance | obligation, status |

FR-SHR-070 requires the audit trail to record every create, update, approval, rejection, export, configuration change, support access and DFA sync, so in practice audit consumes every event plus direct audit writes for logins and sensitive views (see README, contract gaps).

## Synchronous dependencies (calls out)

- MinIO WORM bucket (daily root hashes)

## Contract additions from DECISIONS.md (binding)

### APIs you now also provide

| Method and path | Purpose | Called by | Decision |
|---|---|---|---|
| POST /audit-records | Delivery endpoint for audit_outbox records | cdc-relay | D-03 |

### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| audit record (audit_outbox) | every service (via smss-chassis) | actor, action, entity, before/after, IP/device | D-03 |
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/audit/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
