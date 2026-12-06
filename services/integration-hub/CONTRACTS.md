# integration-hub – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| Internal only; adapters per provider (section 19) | External calls |

Base path: `/api/integration-hub/v1/...`. The SRS lists **key** endpoints only; derive the rest from SPEC.md and publish the full OpenAPI 3.1 file at `services/integration-hub/contracts/openapi.yaml` before implementation.

## Events this package publishes

None in the §18.4 catalogue.

## Events this package consumes

None in the §18.4 catalogue.

## Synchronous dependencies (calls out)

- provider-sim over HTTP (all 13 ports)
- Vault (per-MFI provider credentials)
- payment-tracker and collections (routing inbound callbacks)
- institution-iam (metering, FR-PLT-040 / INT-006)

## Contract additions from DECISIONS.md (binding)


### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| hub.CrbDisputeReceived | compliance-reporting | bureau, dispute ref, subject | D-06 |
| hub.ComplaintReferralReceived | compliance-reporting | BoT ref, complainant, details | D-06 |
| hub.SubmissionAcknowledged | compliance-reporting, aml, loan-servicing | port, correlation id, ack ref | D-06 |
| hub.SubmissionRejected | compliance-reporting, aml, loan-servicing | port, correlation id, reason, rejection file ref | D-06 |
| hub.ClaimDecisionReceived | loan-servicing | insurer, claim ref, decision, amount | D-06, D-13 |
| hub.ScreeningListPublished | aml | list, version, entries ref | D-06 |
| hub.SmsDeliveryReport | notifications | message id, final status, delivered at | D-06 |
| hub.PaymentReversalReported | payment-tracker | provider, provider txn id, reason (reversal, bounced deposit) | D-06 |
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Additional synchronous calls

- payment-tracker `POST /payments/inbound` and `POST /payments/{ptxId}/evidence` (D-05)
- exceptions via `exception.Raised` for unknown-account callbacks (D-04, D-05)

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/integration-hub/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
