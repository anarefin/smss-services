# 01: Publish the integration-hub contract (13 ports, callback intake, hub events)

**Requirements:** INT-001

**What to build:** Before any implementation, publish the integration-hub contract through a contract branch so every business service can code against provider-neutral ports. It defines one internal API per capability (IdentityVerification, CreditBureauEnquiry, CreditBureauFile, Payout, Collection, AccountNameLookup, StatementFetch, Sms, Email, RegulatorySubmission, FiuSubmission, Insurance, ScreeningLists), each with a provider-neutral request/response model and the single outcome taxonomy, plus the inbound callback endpoint the simulators call, the binding administration API, and the D-06 hub event schemas.

**Blocked by:** None (can start immediately)

**Status:** done

- [x] OpenAPI 3.1 file for integration-hub published under the integration-hub contracts area (base path per §18.1), internal-only, client-credentials JWT required
  - `contracts/openapi.yaml`, base path `/api/integration-hub/v1`, security `keycloak` (client-credentials JWT, D-14), callers per operation in `x-callers` (CC-008).
- [x] INT-001: one port per capability, all 13 listed, each with a provider-neutral request and response model — no provider names, provider-specific fields or simulator concepts in any port model
  - Tags and paths for all 13 ports; models are neutral (no provider names or provider field names; the only provider-shaped surface is the callback intake body, which is not a port model). `format_id` constants are SMSS interim format ids (SIM-011), not provider fields. Includes the CreditBureauFile dispute resolution (`POST /credit-bureau-disputes/{disputeId}/resolution`, answers compliance-reporting#19).
- [x] INT-001: every port response uses one outcome taxonomy: ACCEPTED, SUCCEEDED, FAILED (with a provider-neutral reason code from a published code list), UNKNOWN, UNAVAILABLE
  - `PortResult.outcome` (`Outcome` enum) on every port response; `ReasonCode` enum with meanings in `components.x-reason-codes`; FAILED requires `reason_code` (`PortResultRules`). Circuit open is an outcome (UNAVAILABLE `CIRCUIT_OPEN` or ACCEPTED `queued`), not a problem code.
- [x] Every port response and every record-bearing payload carries `provider_mode` (SIMULATED in this edition) and the provider reference
  - `provider_mode` and `provider_reference` are required in `PortResult`; `provider_mode` is required in every `hub.*` payload, in `Binding`, and as `X-Provider-Mode` on document and file responses; watermark text in `info.x-simulated-watermark`.
- [x] Inbound callback endpoint specified per provider profile (signature header, acknowledgement response, deadline semantics)
  - `POST /callbacks/{profile}`: signature scheme per profile (`SIM_HMAC_SHA256` with the `X-Sim-*` headers of CC-005), timestamp tolerance 300 s [Default], `202 CallbackReceipt` within the profile's `ack_deadline` (5 s [Default]), no Idempotency-Key, dedupe on the provider transaction id; per-profile rules readable at `GET /provider-profiles/{profile}`.
- [x] Binding administration endpoints (per MFI and capability: provider profile, mode, endpoint, credential reference) specified; `live` mode documented as reserved and rejected
  - `GET/POST /bindings`, `GET/PATCH /bindings/{bindingId}`; `mode: live` → `422 BINDING_MODE_REJECTED`, nothing stored; credential only as a `vault:` reference. Credential generation at onboarding is an open item (#03).
- [x] Every state-changing POST/PATCH declares Idempotency-Key; errors are RFC 9457 problem+json with stable codes listed (e.g. binding mode rejected, binding missing, circuit open, signature invalid)
  - Every port POST, binding POST/PATCH and the status query; exceptions: callback intake (provider callbacks carry none) and `/events` (chassis inbox). Catalogue in `components.x-problem-codes`, incl. `BINDING_MODE_REJECTED`, `BINDING_MISSING`, `SIGNATURE_INVALID`; circuit open is reported as reason code `CIRCUIT_OPEN` (see above).
- [x] Event JSON Schemas for hub.CrbDisputeReceived, hub.ComplaintReferralReceived, hub.SubmissionAcknowledged, hub.SubmissionRejected, hub.ClaimDecisionReceived, hub.ScreeningListPublished, hub.SmsDeliveryReport, hub.PaymentReversalReported (payloads per D-06), on the chassis event envelope
  - Deferred part (developer decision from CC-006): the eight schemas and their example fixtures (`contracts/events/examples/*.example.json`) are published, pass `lintContracts`, and the examples (plus negative variants) were validated with Python `jsonschema` draft 2020-12 against the chassis envelope. The executable JUnit contract test needs code under `src/`, which a contract branch may not touch; it is built in integration-hub#02 against those fixtures.
- [x] `reporting-view.yaml` published (stable columns for provider call and metering facts)
  - `port_operation`, `provider_binding`, `provider_usage_daily`, `view_version: 1`.
- [x] Contract branch flow: CONTRACTS-INDEX updated, new CC section in the ledger with one PENDING line per consumer (customer-origination, loan-servicing, collections, compliance-reporting, aml, notifications, payment-tracker, documents, provider-sim, qa-e2e, and any other port caller)
  - CONTRACTS-INDEX rows (published line, New APIs rows, event rows); CC-008 with 15 PENDING lines (aml, cdc-relay, collections, compliance-reporting, customer-origination, documents, finance, institution-iam, loan-servicing, migration-service, notifications, payment-tracker, provider-sim, qa-e2e, web-workspace).
