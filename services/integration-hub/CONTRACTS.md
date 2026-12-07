# integration-hub – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| Internal only; adapters per provider (section 19) | External calls |

Base path: `/api/integration-hub/v1/...`. The SRS lists **key** endpoints only; the endpoints derived from SPEC.md, the decisions and the callers' needs are published in `services/integration-hub/contracts/openapi.yaml` (CC-008).

## Published contract files (CC-008)

| File | Content |
|---|---|
| `contracts/openapi.yaml` | OpenAPI 3.1, base path `/api/integration-hub/v1`, every endpoint below; the outcome taxonomy (`Outcome`), the provider-neutral reason-code list (`ReasonCode` enum, meanings in `components.x-reason-codes`), the problem-code catalogue in `components.x-problem-codes` (`source: chassis` marks chassis codes), per-operation codes in `x-problem-codes`, the INT-007 watermark text in `info.x-simulated-watermark`; model, tenancy, callers, unknown-outcome and queue semantics in `info.description` |
| `contracts/events/*.json` | JSON Schema 2020-12 of the eight D-06 events, version 1, in the §18.3 envelope (`smss-chassis/events/EventEnvelope.json`): `CrbDisputeReceived`, `ComplaintReferralReceived`, `SubmissionAcknowledged`, `SubmissionRejected`, `ClaimDecisionReceived`, `ScreeningListPublished`, `SmsDeliveryReport`, `PaymentReversalReported` |
| `contracts/events/examples/*.example.json` | One example per event, the contract-test fixtures: each must validate against its schema (with the chassis envelope), and the negative variants (other event type or source, missing `provider_mode`, money as a JSON number, DELIVERED with outcome FAILED, a partial claim approval without amount) must not |
| `contracts/reporting-view.yaml` | Stable column list of the `integration_hub` tables for the reporting projector (D-09), `view_version: 1`: provider-call facts `port_operation` (without FIU_SUBMISSION rows, tipping-off), `provider_binding` (no endpoint, credential or accounts) and metering facts `provider_usage_daily` |

### Endpoints (CC-008)

All under `/api/integration-hub/v1`. Callers are services with a Keycloak client-credentials JWT (D-14); `x-callers` names the clients each port admits. Every state-changing POST and PATCH requires `Idempotency-Key`, and a replay never makes a second provider call; the callback intake (provider callbacks carry no key; deduplicated on the provider transaction id) and `POST /events` (chassis inbox) take none. Binding PATCH needs `If-Match`. No DELETE. The MFI is named in the `mfi` query parameter as on provider-sim's control API (platform-level tokens must send it, `400 MFI_REQUIRED`; a token with `mfi_id` must name its own MFI, `404 MFI_SCOPE_MISMATCH`); a body `mfi_id` is refused with `400 MFI_ID_NOT_ACCEPTED`. Money as strings with two decimals; lists cursor-paginated (`?limit&cursor`, max 500, `{items, next_cursor}`).

Every port call returns a `PortResult`: `operation_id`, `port`, `operation`, `client_reference`, `outcome` (ACCEPTED, SUCCEEDED, FAILED, UNKNOWN, UNAVAILABLE), `reason_code` (required for FAILED), `queued` (true only while held behind an open circuit: outcome UNAVAILABLE, reason `CIRCUIT_OPEN`, no provider reference; never for Payout and Collection), `provider_mode` (SIMULATED), `provider_profile` (opaque), `provider_reference`, timestamps and a port-specific `result`. Every outcome is a 2xx; problem+json only when the hub refuses the request itself. Callers never name a provider: where the MFI has several ACTIVE bindings for a port, Payout, Collection and AccountNameLookup requests may name one by its opaque `binding_id` (from `GET /bindings`).

| Method and path | Port / purpose | Callers |
|---|---|---|
| `POST /identity-verifications`, `GET /identity-verifications/{operationId}` | IdentityVerification: demographic or biometric check; match score and registered particulars | customer-origination |
| `POST /credit-enquiries`, `GET /credit-enquiries/{operationId}`, `GET /credit-enquiries/{operationId}/report` | CreditBureauEnquiry: structured report (summary, accounts, adverse information; "no record" is SUCCEEDED with `subject_found: false`) and the report document | customer-origination |
| `POST /credit-bureau-files`, `GET /credit-bureau-files/{operationId}`, `GET …/acceptance-file`, `GET …/rejection-file` | CreditBureauFile: monthly file (interim format, multipart); outcome by `hub.SubmissionAcknowledged` / `hub.SubmissionRejected` with the `operation_id` as correlation id | compliance-reporting |
| `POST /credit-bureau-disputes/{disputeId}/resolution` | CreditBureauFile: the lender's dispute outcome (UPHELD / NOT_UPHELD / CORRECTED + corrected record) back to the bureau that raised `hub.CrbDisputeReceived` (FR-CMP-023; answers compliance-reporting#19) | compliance-reporting |
| `POST /payouts`, `GET /payouts/{operationId}`, `POST /payouts/{operationId}:status-query` | Payout: wallet or bank payout; never resent on UNKNOWN; status query (refused on a profile without one, `422 OPERATION_NOT_SUPPORTED_BY_PROFILE`); every callback and status-query result is also handed to payment-tracker as evidence (D-05) | payment-tracker |
| `POST /collection-requests`, `GET /collection-requests/{operationId}` | Collection: push payment request to a payer's wallet; inbound payments themselves go hub → payment-tracker `POST /payments/inbound` (D-05) | collections, payment-tracker |
| `POST /account-name-lookups`, `GET /account-name-lookups/{operationId}` | AccountNameLookup: registered wallet name (the caller compares) | customer-origination, payment-tracker |
| `GET /statements?account&date&refresh`, `GET /statements/{statementId}`, `GET /statements/{statementId}/raw` | StatementFetch: wallet or bank statement of one MFI account for a day in one neutral line model; not ready → UNAVAILABLE `STATEMENT_NOT_READY`; raw kept | finance, payment-tracker |
| `POST /sms-messages`, `GET /sms-messages/{operationId}` | Sms: one text, one recipient; final status by `hub.SmsDeliveryReport` | notifications |
| `POST /emails`, `GET /emails/{operationId}` | Email: one message to the bound relay | notifications |
| `POST /regulatory-submissions`, `GET /regulatory-submissions/{operationId}` | RegulatorySubmission: return (interim format) + optional pack; outcome by submission events | compliance-reporting |
| `POST /fiu-submissions`, `GET /fiu-submissions/{operationId}` | FiuSubmission: STR (interim XML); aml only (tipping-off) | aml |
| `POST /insurance-bordereaux`, `GET …/{operationId}`, `POST /insurance-claims`, `GET …/{operationId}` | Insurance: bordereau and claim; acknowledgement by submission events, decision by `hub.ClaimDecisionReceived` (D-13) | loan-servicing |
| `GET /screening-lists`, `GET /screening-lists/{listId}/versions/{version}/entries` | ScreeningLists: lists (cursor-paginated) and entries of a version (cursor-paginated; `listId` pattern `^[A-Za-z0-9_-]{1,64}$`; `entries_ref` of `hub.ScreeningListPublished`) | aml |
| `POST /callbacks/{profile}` | Callback intake (INT-004): store raw, check source allow-list, profile, signature and timestamp, acknowledge `202` within the profile's deadline, dedupe on the provider transaction id, process asynchronously | provider-sim (simulated profiles) |
| `GET /bindings`, `POST /bindings`, `GET /bindings/{bindingId}`, `PATCH /bindings/{bindingId}` | Binding administration (INT-002): capability, profile, mode, endpoint, credential reference, account identifiers; `live` rejected `422 BINDING_MODE_REJECTED` | sse-operator, institution-iam (onboarding stage 2); MFI services read |
| `GET /provider-profiles`, `GET /provider-profiles/{profile}` | Provider profiles with timeouts, retryable operations, callback rules and finality rules, versioned by `rules_version` (developer decision CC-008) | payment-tracker, any service client, web-workspace (SSE operators) |
| `POST /events` | Chassis inbox: `exceptions.StatusChanged` | cdc-relay |

Why the endpoints beyond the ticket's list exist:

- `GET /<port>/{operationId}` on every port — asynchronous ports finish later (callback, queue drain); synchronous ones can be re-read after a client timeout instead of calling the provider again (INT-003: no blind resend).
- `POST /payouts/{operationId}:status-query` — INT-010 acceptance (trigger 903) and payment-tracker's "Payout (instruction + status query)" (payment-tracker CONTRACTS.md).
- `POST /credit-bureau-disputes/{disputeId}/resolution` — FR-CMP-023 "sent back to the bureau"; the simulated bureau has the matching operation (provider-sim `resolveDispute`); compliance-reporting#19 open question.
- `…/acceptance-file`, `…/rejection-file`, `/statements/{id}/raw`, `/credit-enquiries/{id}/report` — the "rejection file ref" of D-06 and the raw evidence the hub stores (INT-004, SIM-002).
- `GET /provider-profiles…` — developer decision CC-008: the hub serves the per-profile finality rules (payment-tracker#04 open question).

### Outcome taxonomy and reason codes (INT-001)

| Outcome | Meaning |
|---|---|
| ACCEPTED | The provider took the request (provider reference set when it gave one); the result follows (callback, status query, statement, event). Never used for a call that has not reached the provider. |
| SUCCEEDED | Done. For a payout, payment-tracker decides finality with the profile's finality rules. |
| FAILED | Refused or failed; always with a `reason_code`. |
| UNKNOWN | May or may not have happened (timeout or server error on a non-idempotent call); never resent; resolved by status query, callback or statement. |
| UNAVAILABLE | Nothing done at the provider (outage, circuit open, statement not ready). With `queued: true` the hub sends the call when the circuit closes (later outcome by `GET /<port>/{operationId}` and the events); otherwise the caller may try later. |

Reason codes (meanings, outcomes and ports in `components.x-reason-codes`): `PROVIDER_TIMEOUT`, `PROVIDER_UNAVAILABLE`, `PROVIDER_ERROR`, `CIRCUIT_OPEN`, `STATEMENT_NOT_READY`, `IDENTITY_NOT_FOUND`, `IDENTITY_DATA_MISMATCH`, `BIOMETRIC_NO_MATCH`, `ACCOUNT_NOT_FOUND`, `ACCOUNT_CLOSED`, `ACCOUNT_INVALID`, `ACCOUNT_LIMIT_EXCEEDED`, `ACCOUNT_SUSPENDED`, `INSUFFICIENT_FUNDS`, `TRANSACTION_EXPIRED`, `TRANSACTION_NOT_FOUND`, `PAYER_DECLINED`, `PAYER_NO_RESPONSE`, `SENDER_ID_NOT_REGISTERED`, `MESSAGE_TOO_LONG`, `RECIPIENT_UNREACHABLE`, `MESSAGE_EXPIRED`, `MESSAGE_REJECTED`, `FILE_STRUCTURE_INVALID`, `UNSUPPORTED_FORMAT_VERSION`, `TEMPLATE_UNKNOWN`, `PERIOD_MISMATCH`, `RECORD_INVALID`, `FIELD_INVALID`, `RECORDS_REJECTED`, `REJECTED_BY_RECIPIENT`, `DUPLICATE_SUBMISSION`, `POLICY_UNKNOWN`, `TOTALS_MISMATCH`, `REJECTED_BY_PROVIDER`. The provider's own codes stay in the hub's masked call log; each adapter maps them (mapping guidance in `services/provider-sim/contracts/providers/*.yaml`). The itemised findings of a rejected submission (`reasons[].code`) use the same list, with optional neutral free text in `detail`.

Circuit open is an outcome, not a problem: every port answers `UNAVAILABLE` `CIRCUIT_OPEN` (nothing was sent). Queueable ports (credit bureau file, regulatory and FIU submissions, bordereau and claim, SMS, email) also hold the call in a durable queue (`queued: true`, provider reference null) and send it when the circuit closes (INT-003: work queues, no data loss); its later outcome is read with `GET /<port>/{operationId}` and the events. **Payout and Collection are never queued**: UNAVAILABLE means nothing was sent and payment-tracker (or collections) owns any retry, as a new attempt; ACCEPTED keeps meaning "the provider took the request" (payment-tracker#03 records instruction_accepted with the provider reference). `CIRCUIT_OPEN` is therefore in the reason-code list, not in `x-problem-codes` (INT-001 makes UNAVAILABLE an outcome; INT-010 needs "circuit opens, work queues" to be visible per operation).

### Hub-specific problem codes

`MFI_REQUIRED`, `MFI_SCOPE_MISMATCH`, `MFI_ID_NOT_ACCEPTED`, `BINDING_MISSING`, `BINDING_AMBIGUOUS`, `BINDING_MODE_REJECTED`, `BINDING_EXISTS`, `BINDING_ACCOUNT_IN_USE`, `ADAPTER_SUITE_NOT_PASSED` (INT-012, integration-hub#14), `PROVIDER_PROFILE_NOT_FOUND`, `PROFILE_CAPABILITY_MISMATCH`, `OPERATION_NOT_SUPPORTED_BY_PROFILE`, `SIGNATURE_INVALID`, `CALLBACK_TIMESTAMP_INVALID`, `CALLBACK_SOURCE_NOT_ALLOWED`, `CALLBACK_PROFILE_MISMATCH`, `CALLBACK_MALFORMED`; plus the chassis codes listed in the file.

### Callback intake per provider profile (INT-004)

One endpoint, `POST /callbacks/{profile}` (each binding's `callback_url`). Bodies are provider-shaped (simulated profiles: `services/provider-sim/contracts/callbacks/*.json`). Order: store raw → check (source allow-list `403 CALLBACK_SOURCE_NOT_ALLOWED`; profile header and credential id `400 CALLBACK_PROFILE_MISMATCH`; signature `401 SIGNATURE_INVALID`; timestamp `401 CALLBACK_TIMESTAMP_INVALID`; schema `400 CALLBACK_MALFORMED`; a rejected delivery is stored REJECTED, logged, never processed) → acknowledge `202 {delivery_id, status RECEIVED|DUPLICATE, received_at}` within the profile's `ack_deadline` → process asynchronously (route to the MFI by receiving account or short code; normalise to payment-tracker evidence or inbound payment, a D-06 event, or `exception.Raised` for an unknown account).

| Profile signature scheme | Headers | Check |
|---|---|---|
| `SIM_HMAC_SHA256` (simulated profiles) | `X-Sim-Delivery-Id`, `X-Sim-Profile`, `X-Sim-Credential-Id`, `X-Sim-Timestamp`, `X-Sim-Signature`; provider-sim's client-credentials JWT | `sha256=` + hex HMAC-SHA256(secret of (MFI, profile), timestamp + "." + raw body), constant-time compare; timestamp within 300 s [Default] of the chassis clock |

The `X-Sim-*` headers are the simulated profiles' signature scheme only; a live profile adds its own scheme and headers additively, per profile (§19.8). No `Idempotency-Key` on this path (the chassis IdempotencyFilter does not run); duplicates are recognised by provider transaction id plus callback type, never by delivery id. Any non-2xx makes the provider retry.

### Provider profiles and finality rules (developer decision CC-008)

integration-hub owns and serves the per-profile rules (answers payment-tracker#04): `GET /provider-profiles` and `GET /provider-profiles/{profile}` return capabilities, mode, `rules_version` and `rules_effective_from`, timeouts (INT-003), retryable operations, the callback block (signature scheme, timestamp tolerance, ack deadline, callback types) and, for money capabilities, `finality`: `interim_callback`, `callback_is_settlement_evidence`, `status_query` (AVAILABLE / AVAILABLE_AFTER_DELAY / NOT_AVAILABLE) and `status_query_delay`, `acceptance_window`, `final_status_timeout`, `rules[]` (evidence source × outcome → final or not), `reversal_window`, `settlement_lag_days`, `settlement_by_route` (bank), `statement_cutoff_local_time`. Profiles are configuration; a change raises `rules_version` (earlier versions readable with `?rules_version=`), so payment-tracker records the version it classified with. Seed values follow provider-sim's published finality table (SIM-010, `providers/mm.yaml` `x-finality-profiles`, `providers/bank.yaml` `x-bank-profiles`).

### Bindings (INT-002)

Per MFI, capability and provider profile: `mode` (`simulator`; `live` reserved and rejected `422 BINDING_MODE_REJECTED`, nothing stored), `endpoint`, `credential_ref` (`vault:` location under the MFI's path; the secret never appears in the API, logs, config, images or database), `accounts[]` (the MFI's identifiers at the provider: short code, bank account with purpose, sender ID, sender address, institution code, reporting-entity id, policy number; unique per profile across MFIs, used to route callbacks), `is_default`, `status` (ACTIVE / DISABLED), `callback_url`, `row_version`. Changes are audited in the same transaction (credential reference only). A port call without an ACTIVE binding is `422 BINDING_MISSING`; several ACTIVE candidates, none marked `is_default` and no `binding_id` in the request is `422 BINDING_AMBIGUOUS`; a `binding_id` that is not an ACTIVE binding of the MFI for the port is `422 BINDING_MISSING`.

## Events this package publishes

None in the §18.4 catalogue. From the decisions: the eight D-06 `hub.*` events (schemas in `contracts/events/`, CC-008) and the chassis events below. Each `hub.*` event is saved with its outbox row in the same transaction as the stored callback, published once (duplicates are not republished), under the MFI the callback was routed to, and carries `provider_mode`, `provider_profile` (the role — bureau, regulator, insurer, list or SMS provider — is in the field description) and `provider_reference`. The D-06 correlation id of submission and claim events is the envelope `correlation_id` (always the submission's or claim's `operation_id`), not repeated in the payload. Path fields (`entries_ref`, `*_file_ref`) carry anchored patterns on `/api/integration-hub/v1/...`; consumers build paths from the ids and never follow other URLs. `list_id` has pattern `^[A-Za-z0-9_-]{1,64}$`.

| Event | aggregate_id | Payload (version 1) |
|---|---|---|
| hub.CrbDisputeReceived | dispute_id | dispute_id, provider_profile (bureau), provider_reference (bureau's dispute ref), subject (national id, name), account_number, dispute_type, description, raised_on, bureau_response_due_on, received_at |
| hub.ComplaintReferralReceived | referral_id | referral_id, provider_profile (regulator), provider_reference (referral ref), referred_at, received_by_regulator_on, complainant (name, msisdn), member_national_id, loan_reference, category, details, received_at |
| hub.SubmissionAcknowledged | operation_id (envelope correlation_id) | port, submission_kind, client_reference, provider_profile, provider_reference, acknowledgement_reference, partially_accepted, record_counts, acceptance_file_ref, rejection_file_ref, acknowledged_at |
| hub.SubmissionRejected | operation_id (envelope correlation_id) | port, submission_kind, client_reference, provider_profile, provider_reference, reason_code, reason, reasons[] (neutral code, detail, location), record_counts, rejection_file_ref, rejected_at |
| hub.ClaimDecisionReceived | claim operation_id (envelope correlation_id) | client_reference, provider_profile (insurer), provider_reference (insurer's claim ref), policy_number, certificate_number, decision, claim_amount, approved_amount, decision_reason, decided_on, payment, received_at |
| hub.ScreeningListPublished | list_id | list_id, list_type, version, previous_version, published_at, entry_count, added, removed, entries_ref, provider_profile (list provider), provider_reference — one event per MFI bound to the list provider |
| hub.SmsDeliveryReport | message_id | message_id (= operation_id), client_reference, provider_profile, provider_reference, final_status, outcome, reason_code, sent_at, delivered_at, final_status_at, segments |
| hub.PaymentReversalReported | provider_txn_id | provider_profile (provider, D-06), provider_reference (the reversal entry), provider_txn_id (original), reason (REVERSAL / BOUNCED_DEPOSIT), original_direction, original_operation_id, client_reference, account, amount, reason_detail, reversed_at, value_date |

## Events this package consumes

None in the §18.4 catalogue. From the decisions: `exceptions.StatusChanged` (D-04).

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

## Open items (CC-008)

Every **[Default]** below is a configuration parameter, not a hard-coded value; a later decision changes data, not code.

- **Finality rules owner (decided by the developer, CC-008).** integration-hub serves the per-profile finality rules through `GET /provider-profiles…`; payment-tracker fetches them and records `rules_version` (payment-tracker#04). The rule values (`acceptance_window`, `final_status_timeout`, timeouts, retryable operations) are seeded in integration-hub#04 / #06 from provider-sim's published SIM-010 table where it gives them; where it does not (acceptance window, final-status timeout, per-operation timeouts) they are [Default] values still to be set.
- **Inbound SMS reply (not in this contract).** provider-sim publishes no mobile-originated SMS surface, so the Sms port has no inbound message and no event for a reply. Open for migration-service#09 (balance-confirmation reply keyword): adding it needs a provider-sim surface first, then a hub event by a later CC. An outbound OTP (customer-origination#06) needs nothing new: it is an ordinary `POST /sms-messages`.
- **No bank account-name check.** AccountNameLookup covers mobile wallets only (`account_type` `MOBILE_WALLET`): customer-origination#23 asks for a bank account check, but provider-sim `providers/bank.yaml` has no name-lookup operation. `BANK_ACCOUNT` is added additively once provider-sim publishes one.
- **DECISIONS.md entry needed (owner: the DECISIONS.md maintainer).** Two departures from SHARED-CORE §18.1 follow the provider-sim precedent but are not yet decisions: (1) the MFI named in the `mfi` query parameter for platform-level tokens; (2) no `Idempotency-Key` on `POST /callbacks/{profile}` (provider callbacks carry none; dedupe on the provider transaction id) and on `POST /events` (chassis inbox, by `event_id`). A contract run may not edit DECISIONS.md.
- **Callback signature schemes.** The `X-Sim-*` headers and `SIM_HMAC_SHA256` are the simulated profiles' scheme; a live profile adds its own scheme (`callback.signature_scheme` value and headers) additively, per profile, by a later CC.
- **HMAC secret sharing and credential provisioning (integration-hub#03, provider-sim#02, #06).** The contract fixes the binding's `credential_ref` and the signature scheme only. Open: which component generates the per-MFI simulator credential and signing secret at onboarding stage 2 (institution-iam's onboarding workflow calling `POST /bindings`, or a hub-owned step), and how provider-sim learns the same values (shared Vault path or hub-side registration; SIM-001 lets provider-sim call only the hub).
- **INT-007 live-migration guard (integration-hub#08).** "Records with provider_mode = SIMULATED can never be migrated into an environment bound to live providers": where it is enforced (migration-service import guard, the hub's binding switch, or both) is open. This contract only rejects `live` bindings.
- **Tenancy of port calls.** Business services call with client-credentials tokens that carry no `mfi_id`; the hub therefore takes the MFI from the `mfi` query parameter (provider-sim control-API pattern) and admits only the clients in `x-callers`. If the chassis later puts the MFI into service tokens, the parameter becomes optional by an additive CC.
- **Several bindings per capability.** INT-002 says "per MFI and capability"; an MFI can hold more than one mobile-money or bank profile for Payout and Collection, or report to both bureaux. The contract keys bindings by (MFI, capability, profile) with `is_default`, and lets a Payout, Collection or AccountNameLookup call name an opaque `binding_id` from `GET /bindings` (else the default binding, else `422 BINDING_AMBIGUOUS`); callers never name a provider. How a payout should be routed between several bindings (e.g. by the beneficiary's mobile operator) is not specified and stays open; until it is, the caller picks a binding or the MFI marks a default. Whether the monthly CRB file must go to every bureau is for compliance-reporting to decide (one submission per bureau binding).
- **Partially accepted CRB file.** Reported as `hub.SubmissionAcknowledged` with `partially_accepted: true`, `record_counts` and `rejection_file_ref`; only a file rejected as a whole is `hub.SubmissionRejected`. Confirm with compliance-reporting#18.
- **payment-tracker hand-over (D-05).** payment-tracker#01 has not published `POST /payments/inbound` and `POST /payments/{ptxId}/evidence`. The fields the hub will send are listed in the Payout and Collection descriptions; the hub adopts payment-tracker's published schema when it appears.
- **Callback deadlines and allow-list.** Acknowledgement deadline 5 s [Default] (proposal; provider-sim fixes none), timestamp tolerance 300 s [Default] (as provider-sim assumes); the source allow-list per profile is configuration (client id and network), not exposed by the API.
- **Exception types (D-04).** `HUB_CALLBACK_UNKNOWN_ACCOUNT` [Default] (FR-COL-011, callback for an account no MFI is bound to); severity and owner role set in integration-hub#07.
- **Usage meters (D-23, integration-hub#08).** Not named in D-23. [Default] proposal: one meter per port, `provider.<port in lower case>` (e.g. `provider.payout`, `provider.sms`; the chassis meter pattern allows no hyphen), `tariff_profile` = provider profile; confirm with institution-iam's usage statement. The tariff table per profile is effective-dated configuration with no API in this contract.
- **Watermark language.** `info.x-simulated-watermark` carries the SRS English text only; a Kiswahili text is not defined (NFR-USE-001).
- **Interim format ids.** `format_id` values (`smss-interim-crb-monthly-file`, `smss-interim-bot-returns`, `smss-interim-str-goaml`) are SMSS's own interim formats (SIM-011, OI-04, OI-12, OI-14), not provider fields; a final format is a new format id or version by a later CC (OI-25).
- **MFI status guard.** Whether a suspended or read-only MFI may still use ports (e.g. receive inbound money, file returns) is not decided; the contract adds no guard code.
- **FIU tipping-off in reporting.** `reporting-view.yaml` does not replicate `port_operation` rows of port FIU_SUBMISSION; FIU usage appears only in aggregate in `provider_usage_daily`.
- **Contract test.** The executable contract test (JUnit, validating `events/examples/*.example.json` and the negative variants against the schemas with the chassis envelope, and the port suites of INT-012) lands in integration-hub#02 / #14, because a contract run may not add code under `src/`. For CC-008 the same checks were run with Python `jsonschema` (draft 2020-12), `./gradlew :services:integration-hub:lintContracts` and `@redocly/cli lint`.
