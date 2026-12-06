# payment-tracker – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| POST /payments, GET /payments/{ptxId} | Payments |

Base path: `/api/payment-tracker/v1/...`. The SRS lists **key** endpoints only; derive the rest from SPEC.md and publish the full OpenAPI 3.1 file at `services/payment-tracker/contracts/openapi.yaml` before implementation.

## Events this package publishes

| Event | Consumers | Key payload |
|---|---|---|
| payments.AttemptStateChanged | customer-origination, finance | ptx, attempt, state |

Publish one JSON Schema per event at `services/payment-tracker/contracts/events/` using the §18.3 envelope.

## Events this package consumes

| Event | Producer | Key payload |
|---|---|---|
| origination.LoanApproved | customer-origination | terms |

## Synchronous dependencies (calls out)

- integration-hub ports Payout (instruction + status query) and Collection
- Temporal (LoanPayout activities are called by customer-origination's workflow)

## Contract additions from DECISIONS.md (binding)

### APIs you now also provide

| Method and path | Purpose | Called by | Decision |
|---|---|---|---|
| POST /payments/inbound | Inbound C2B and bank credits from the hub | integration-hub | D-05 |
| POST /payments/{ptxId}/evidence | Payout callbacks and status-query results from the hub | integration-hub | D-05 |

### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| payments.InboundPaymentRecorded | collections | ptx_id, provider txn id, receiving account, payer, amount, value date | D-05 |
| payments.PaymentSettled | finance, customer-origination, loan-servicing, collections | ptx_id, purpose, amount, evidence source, value date | D-08 |
| payments.PaymentReversed | finance, loan-servicing, collections | ptx_id, purpose, reversal evidence | D-08 |
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| hub.PaymentReversalReported | integration-hub | provider, provider txn id, reason (reversal, bounced deposit) | D-06 |
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/payment-tracker/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
