# aml – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

None listed in §18.2. Every service still exposes `/events` (inbox endpoint for the relay) and health/readiness/metrics (NFR-OPS-001). Derive any further endpoints from SPEC.md and publish them before implementation.

## Events this package publishes

None in the §18.4 catalogue.

## Events this package consumes

| Event | Producer | Key payload |
|---|---|---|
| customer.MemberReady | customer-origination | member, kyc ref |
| loan.RepaymentAllocated | loan-servicing | split, value date, balances |
| collections.PaymentReceived | collections | receipt, channel, value date; payload gains payer identity |

## Synchronous dependencies (calls out)

- integration-hub ports ScreeningLists, FiuSubmission
- documents (case documents, STR files)

## Contract additions from DECISIONS.md (binding)

### APIs you now also provide

| Method and path | Purpose | Called by | Decision |
|---|---|---|---|
| POST /aml/screenings; GET /aml/members/{id}/risk | Synchronous CDD screening and risk rating (FR-MEM-005) | customer-origination | D-02 |
| GET /aml/members/{id}/eligibility-flag | Neutral refer_to_mlro flag for repeat-loan eligibility | customer-origination | D-21 |

### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| hub.SubmissionAcknowledged | integration-hub | port, correlation id, ack ref | D-06 |
| hub.SubmissionRejected | integration-hub | port, correlation id, reason, rejection file ref | D-06 |
| hub.ScreeningListPublished | integration-hub | list, version, entries ref | D-06 |
| institution.TaskDecided | institution-iam | task, business key, decision, approver, comment | D-24 |
| origination.PayoutConfirmed | customer-origination | payload gains beneficiary name and MSISDN/account | D-02 |
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Additional synchronous calls

- institution-iam `POST /tasks` where MLRO decisions need a second approver (D-24)

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/aml/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
