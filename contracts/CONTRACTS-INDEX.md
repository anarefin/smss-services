# SMSS interface contracts index

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition), sections 18.2, 18.4, 19.1 (ports) and 19.5. This is the single list every agent codes against. Per-package views are in each package's `CONTRACTS.md`.

Binding additions from `../DECISIONS.md` are merged below and marked with their decision ID.

Rules (00-common §18): contract-first, OpenAPI 3.1 per service, JSON Schema per event in the shared registry, reviewed before code. A package may only call or consume what is listed here or published by the owner; anything missing is raised as a contract change request in `contracts/CHANGE-REQUESTS.md`, never invented locally. All gaps found at split time are closed in `../DECISIONS.md`.

### Registry layout (contract registry skeleton, smss-chassis#01)

Each owner publishes its contracts under `<pkg-dir>/contracts/`, inside its own package directory (directory from the root `CLAUDE.md` table):

| Path | Content | Lint |
|---|---|---|
| `<pkg-dir>/contracts/openapi.yaml` | The package's HTTP API, OpenAPI 3.1, base path `/api/<service>/v1` (§18.1) | OAS 3.1 meta-schema |
| `<pkg-dir>/contracts/events/<EventName>.json` | One JSON Schema 2020-12 per published event, `$id` `https://smss.local/contracts/<package>/events/<EventName>.json` (identifier only, never fetched); refines the §18.3 envelope with `allOf: [{"$ref": "../../smss-chassis/events/EventEnvelope.json"}]` or, inside smss-chassis, `EventEnvelope.json` | JSON Schema meta-schema |
| `<pkg-dir>/contracts/*.md` | Human notes (for a library: its public API and stability levels) | none |
| other `*.json` / `*.yaml` | Data such as golden-vector bundles | must parse |

Lint runs in `./gradlew build` (each JVM module's own `lintContracts` over its `<pkg-dir>/contracts/`, and the root `lintContracts` over those of the non-JVM packages: `deploy/`, `apps/web-workspace/`, `apps/dfa-android/`), from the platform-compose build-logic. Changes to a published file follow `../CONTRACT-CHANGES.md`.

**Published:** smss-chassis — `libs/smss-chassis/contracts/public-api.md` (library API, artifact `com.smss:smss-chassis`), `events/EventEnvelope.json` (§18.3, D-30), `events/ExceptionRaised.json`, `events/ExceptionResolved.json` (D-04), `events/UsageReported.json` (D-23) — CC-001.

**Published:** smss-loan-math — `libs/smss-loan-math/contracts/public-api.md` (library API and conventions, artifact `com.smss:smss-loan-math`, signature baseline `public-api.txt`), `golden-vectors.json` (golden-vector bundle, also downloadable as `com.smss:smss-loan-math:<version>:golden-vectors@json`, D-17) and its JSON Schema `golden-vectors.schema.json` — CC-002.

**Published:** institution-iam — `services/institution-iam/contracts/openapi.yaml` (OpenAPI 3.1, base path `/api/institution-iam/v1`, problem-code catalogue `components.x-problem-codes`), `events/BranchDayOpened.json`, `events/BranchDayClosed.json`, `events/BranchDayProvisionallyClosed.json`, `events/DeviceEnrolled.json`, `events/DeviceBlocked.json`, `events/CentreChanged.json`, `events/PortfolioTransferred.json`, `events/TaskDecided.json`, `events/MfiStatusChanged.json` (G3), `events/TenantPlacementChanged.json` (CR #1), `reporting-view.yaml` (D-09) — CC-003.

**Published:** audit — `services/audit/contracts/openapi.yaml` (OpenAPI 3.1, base path `/api/audit/v1`, problem-code catalogue `components.x-problem-codes`, hash-chain algorithm `SMSS-AUDIT-CHAIN-1`), `events/AuditRecord.json` (the audit record: §18.3 envelope with `event_type` `audit.RecordWritten`, written by the smss-chassis audit writer, delivered by cdc-relay, D-03), `reporting-view.yaml` (D-09) — CC-004.

**Published:** provider-sim — `services/provider-sim/contracts/openapi.yaml` (OpenAPI 3.1 control and inspection API, base path `/api/provider-sim/v1`; SRS §19.5 `/sim/v1/X` = `/api/provider-sim/v1/X`; problem-code catalogue `components.x-problem-codes`, incl. `SIM_CLOCK_FROZEN` for CR #6; tenant via `mfi`, `404 MFI_SCOPE_MISMATCH`), `common.yaml` (shared ProblemDetail, Money, SignedMoney, provider problem codes), `providers/{nida,crb,mm,bank,sms,email,bot,fiu,ins,lists}.yaml` (provider-shaped simulated provider surfaces under `/providers/...`, called only by integration-hub; SIM-MM finality rules per profile, SIM-010), `callbacks/*.json` + `callbacks/README.md` (callback payloads, HMAC-SHA256 signing per MFI and profile, no Idempotency-Key: hub dedupes on provider transaction id), `formats/` (SIM-011 interim formats `smss-interim-bot-returns` 1.0.0 (OI-04), `smss-interim-crb-monthly-file` 1.0.0 with acceptance / rejection files (OI-12), `smss-interim-str-goaml` 1.0.0 XSD (OI-14); OI-25 switch = new schema version), `reporting-view.yaml` (no reporting columns, D-09) — CC-005.

**Published:** documents — `services/documents/contracts/openapi.yaml` (OpenAPI 3.1, base path `/api/documents/v1`, problem-code catalogue `components.x-problem-codes`; tenant from the token, a body `mfi_id` is refused with `400 MFI_ID_NOT_ACCEPTED`; platform templates in G1 global tables; renderer sandbox without external resources; upload limits [Default] PDF 20 MB, images stored ≤ 1 MB), `events/TemplatePublished.json` (`documents.TemplatePublished`, one event per MFI whose effective template changed, under that MFI's `mfi_id`, D-12) with `events/examples/TemplatePublished.example.json`, `reporting-view.yaml` (D-09; tenant tables plus G1 `platform_template` tables, `access_restricted`) — CC-006.

**Published:** rule-engine — `services/rule-engine/contracts/openapi.yaml` (OpenAPI 3.1, base path `/api/rule-engine/v1`, problem-code catalogue `components.x-problem-codes` incl. `RULE_BLOCKED`; `POST /evaluate` returns `rule_key` + `rule_version` for every rule applied and takes no `Idempotency-Key`; tenant from the token, a body `mfi_id` is refused with `400 MFI_ID_NOT_ACCEPTED`; platform rules in G1 global tables, MFI tightenings tenant-scoped; maker-checker through institution-iam tasks), `events/RuleVersionApproved.json` (`rule.RuleVersionApproved`, one event per MFI whose rule value changes, under that MFI's `mfi_id`, D-12) with `events/examples/RuleVersionApproved.example.json`, `reporting-view.yaml` (D-09; G1 `rule`, `rule_version` and tenant `mfi_tightening`) — CC-007.

**Published:** integration-hub — `services/integration-hub/contracts/openapi.yaml` (OpenAPI 3.1, base path `/api/integration-hub/v1`, internal service clients only; the 13 INT-001 ports with provider-neutral models, one `PortResult` with outcome ACCEPTED / SUCCEEDED / FAILED / UNKNOWN / UNAVAILABLE, the provider-neutral reason-code list `components.x-reason-codes`, `provider_mode` and provider reference on every result; ACCEPTED only when the provider took the request, circuit open = UNAVAILABLE `CIRCUIT_OPEN` (queueable ports `queued: true`; Payout and Collection never queued); callers may pick an opaque `binding_id`, never a provider; MFI named in the `mfi` query parameter (provider-sim pattern), a body `mfi_id` is refused with `400 MFI_ID_NOT_ACCEPTED`; Idempotency-Key on every port POST, a replay never calls the provider again; callback intake `POST /callbacks/{profile}` (signed per profile, no Idempotency-Key, deduplicated on the provider transaction id); binding administration with `live` rejected `422 BINDING_MODE_REJECTED`; provider profiles with finality rules (developer decision CC-008); problem-code catalogue `components.x-problem-codes`; watermark text `info.x-simulated-watermark`), `events/{CrbDisputeReceived,ComplaintReferralReceived,SubmissionAcknowledged,SubmissionRejected,ClaimDecisionReceived,ScreeningListPublished,SmsDeliveryReport,PaymentReversalReported}.json` (D-06, chassis envelope; every payload with `provider_mode`, `provider_profile`, `provider_reference`; submission and claim correlation id in the envelope) with `events/examples/`, `reporting-view.yaml` (D-09; `port_operation` without FIU_SUBMISSION rows, `provider_binding`, `provider_usage_daily`) — CC-008.

**Published:** customer-origination — `services/customer-origination/contracts/openapi.yaml` (OpenAPI 3.1, base path `/api/customer-origination/v1`, API 1.0.0; problem-code catalogue `components.x-problem-codes` with one stable code per §16.1 guard failure and the guard map `components.x-transition-guards`; tenant from the token, a body `mfi_id` is refused with `400 MFI_ID_NOT_ACCEPTED`; Idempotency-Key on every state-changing POST / PATCH, If-Match on every PATCH and draft submit / discard; maker-checker through institution-iam tasks of types `customer-origination.<area>.<action>` (D-24), application decisions staged against the open task; identifiers and MSISDN masked except `GET /members/{id}/identity` (audited) and `GET /members/{id}/contact`; AML outcomes never returned; money as two-decimal strings, rates as decimal-fraction strings; G8 list endpoints), `events/{MemberRegistered,MemberUpdated,MemberReady,GroupChanged,MemberDeceased,ProductVersionApproved,ApplicationReceived,ApplicationRefused,LoanApproved,PayoutConfirmed}.json` (chassis envelope; MemberUpdated without NIDA or MSISDN; PayoutConfirmed with beneficiary name and MSISDN / account, D-02; ApplicationRefused notice correlation id and PayoutConfirmed ptx_id in the envelope `correlation_id`) with `events/examples/`, `reporting-view.yaml` (D-09; 18 tenant tables without names, identifiers, contact data, GPS, free text or AML data) — CC-009.

**Published:** finance — `services/finance/contracts/openapi.yaml` (OpenAPI 3.1, base path `/api/finance/v1`, API 1.0.0; problem-code catalogue `components.x-problem-codes`; tenant from the token, a body `mfi_id` is refused with `400 MFI_ID_NOT_ACCEPTED`; Idempotency-Key on every state-changing POST / PATCH, If-Match on every PATCH; journals immutable (no PUT / PATCH / DELETE operation), corrections by reversal + replacement under maker-checker; maker-checker through institution-iam tasks of types `finance.<action>` listed in `components.x-task-types` (D-24); money as two-decimal TZS strings, value date / posting date / accounting period separate; every regulatory or [Default] value from rule-engine with the rule ref recorded; exception types `components.x-exception-types`, usage meters `components.x-usage-meters`, Prometheus gauge `smss_postings_pending{mfi_id}` in `components.x-metrics` (CR #8); G8 list endpoints), `events/{MoneyPosted,PeriodClosed,CapitalBreach,LiquidityBreach}.json` (chassis envelope; MoneyPosted one per posted journal with lines, rule version, value date, posting date and period; CapitalBreach / LiquidityBreach once per breach, not on the alert threshold) with `events/examples/`, `reporting-view.yaml` (D-09; 25 tenant tables without payee or lender names, narratives, statement references or account numbers) — CC-010.

### 18.2 Key endpoints

| Service              | Method and path                                                                          | Purpose                                                                                         |
|----------------------|------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------|
| customer-origination | POST /members, GET /members/{id}, POST /members/{id}/kyc/nida-verify                     | Register and verify member                                                                      |
| customer-origination | POST /members/{id}/consents                                                              | Record consent                                                                                  |
| customer-origination | POST /groups, POST /groups/{id}/members                                                  | Groups                                                                                          |
| customer-origination | GET /products, POST /products/{id}/versions                                              | Products (admin)                                                                                |
| customer-origination | POST /applications, POST /applications/{id}:submit, :recommend, :approve, :refuse        | Application lifecycle                                                                           |
| customer-origination | POST /applications/{id}/crb-enquiries                                                    | CRB enquiry via hub                                                                             |
| customer-origination | POST /applications/{id}/documents/kfs:generate, .../agreement:generate, .../{docId}:sign | Disclosure and signing                                                                          |
| customer-origination | POST /applications/{id}/payout:release                                                   | Start LoanPayout workflow                                                                       |
| loan-servicing       | GET /loans/{id}, GET /loans/{id}/schedule, GET /loans/{id}/transactions                  | Loan view                                                                                       |
| loan-servicing       | GET /loans/{id}/payoff-quote?date=                                                       | Payoff                                                                                          |
| loan-servicing       | POST /loans/{id}:reschedule, :restructure, :write-off, :waive                            | Maker-checker commands                                                                          |
| loan-servicing       | GET /loans/{id}/statements?month=, POST /loans/{id}/settlement-declaration               | Statements                                                                                      |
| loan-servicing       | POST /collateral, POST /collateral/{id}/disposal                                         | Collateral                                                                                      |
| collections          | GET /due-lists?officer=&date=                                                            | Due lists                                                                                       |
| collections          | POST /receipts, POST /receipts/{id}:reverse                                              | Branch receipts                                                                                 |
| collections          | POST /dfa/sync/push, GET /dfa/sync/pull?cursors=                                         | DFA sync                                                                                        |
| collections          | POST /handovers, POST /followups/{id}/contacts, POST /recovery-notices                   | Field operations                                                                                |
| collections          | ~~POST /webhooks/{provider} (hub only)~~ withdrawn (D-05)                                                     | Inbound provider callbacks, routed by account                                                   |
| finance              | GET /gl/trial-balance?period=, POST /journals (manual), POST /statements:import          | Ledger                                                                                          |
| finance              | POST /periods/{id}:close                                                                 | Start PeriodClose                                                                               |
| compliance           | POST /returns/{obligationId}:generate, :approve, :submit                                 | Returns                                                                                         |
| compliance           | POST /crb-files?month=, POST /complaints, POST /aml/cases/{id}/str                       | Compliance                                                                                      |
| rule-engine          | POST /evaluate (rule keys + facts → decision + rule versions)                            | Rules                                                                                           |
| payment-tracker      | POST /payments, GET /payments/{ptxId}                                                    | Payments                                                                                        |
| institution-iam      | POST /branch-days/{date}:open, :close, :provisional-close                                | Branch day                                                                                      |
| integration-hub      | Internal only; adapters per provider (section 19)                                        | External calls                                                                                  |
| provider-sim         | /sim/v1/… (full list in 19.5)                                                            | Simulator control and inspection; sim_operator role and test clients only; absent in production |


### Event catalogue (18.4, producer → consumers)

| Event | Producer | Consumers | Key payload |
|---|---|---|---|
| institution.BranchDayOpened / Closed / ProvisionallyClosed | institution-iam | finance, collections | branch, date, exceptions |
| customer.MemberReady | customer-origination | collections, aml, audit, notifications *(+D-12)* | member, kyc ref — schema `customer-origination/events/MemberReady.json` (CC-009) |
| customer.ProductVersionApproved | customer-origination | loan-servicing, finance, collections | product version — schema `customer-origination/events/ProductVersionApproved.json` (CC-009) |
| origination.ApplicationRefused | customer-origination | notifications, compliance-reporting | reason code, notice due — schema `customer-origination/events/ApplicationRefused.json` (CC-009) |
| origination.LoanApproved | customer-origination | payment-tracker, audit, notifications *(+D-01)* | terms — schema `customer-origination/events/LoanApproved.json` (CC-009) |
| origination.PayoutConfirmed | customer-origination | loan-servicing, aml, notifications *(+D-02)* | ptx_id, value date, evidence; payload gains beneficiary name and MSISDN/account — schema `customer-origination/events/PayoutConfirmed.json` (CC-009) |
| loan.LoanActivated | loan-servicing | finance, collections, notifications, compliance-reporting, customer-origination *(+D-12)* | principal, fees deducted, schedule ref |
| loan.InterestAccrued | loan-servicing | finance | branch, date, totals, loan detail ref |
| loan.FeeCharged | loan-servicing | finance, notifications | fee type, amount |
| loan.RepaymentAllocated | loan-servicing | finance, compliance-reporting, notifications, aml, collections *(+D-07)* | split, value date, balances |
| loan.RepaymentReversed | loan-servicing | finance, notifications, collections *(+D-07)* | original event |
| loan.InstalmentOverdue | loan-servicing | collections, compliance-reporting, notifications *(+D-01)* | DPD, amount overdue |
| loan.ArrearsCleared | loan-servicing | collections |  |
| loan.LoanRestructured | loan-servicing | finance, compliance-reporting, collections | new schedule version |
| loan.LoanClassifiedMonthEnd | loan-servicing | finance, compliance-reporting | class, outstanding |
| loan.LoanWrittenOff | loan-servicing | finance, compliance-reporting, collections | amounts |
| loan.LoanClosed | loan-servicing | finance, customer-origination, compliance-reporting, notifications, collections *(+D-07, D-21)* | outcome; payload gains performance summary (max DPD, late-instalment count) |
| loan.CollateralReleaseDue | loan-servicing | collections, compliance-reporting | due date |
| collections.PaymentReceived | collections | loan-servicing, aml, notifications, finance *(+D-01, D-02, D-08)* | receipt, channel, value date; payload gains payer identity |
| collections.CashHandedOver | collections | finance | officer, amount, deposit ref |
| collections.CustodyDifference | collections | finance, exceptions-recon | amount, officer |
| collections.RecoveryNoticeIssued | collections | compliance-reporting, notifications | delivered on, eligible from |
| finance.MoneyPosted | finance | compliance-reporting | journal ref — schema `finance/events/MoneyPosted.json` (CC-010) |
| finance.PeriodClosed | finance | compliance-reporting | period — schema `finance/events/PeriodClosed.json` (CC-010) |
| finance.CapitalBreach / LiquidityBreach | finance | compliance-reporting, notifications | figures — schemas `finance/events/CapitalBreach.json`, `finance/events/LiquidityBreach.json` (CC-010) |
| compliance.ReturnReady / ReturnSubmitted / FileRejected | compliance | audit, notifications | obligation, status |
| payments.AttemptStateChanged | payment-tracker | customer-origination, finance | ptx, attempt, state |

Consumer names normalised to package names (compliance → compliance-reporting, exceptions → exceptions-recon, dfa-sync → collections (dfa-sync classes)).

### Integration-hub ports (INT-001)

IdentityVerification, CreditBureauEnquiry, CreditBureauFile, Payout, Collection, AccountNameLookup, StatementFetch, Sms, Email, RegulatorySubmission, FiuSubmission, Insurance, ScreeningLists. Outcome taxonomy: ACCEPTED, SUCCEEDED, FAILED (provider-neutral reason code), UNKNOWN, UNAVAILABLE.

Published in `services/integration-hub/contracts/openapi.yaml` (CC-008); endpoints in the New APIs table below.

### 19.5 Simulator API

All paths are on provider-sim, reachable only from the internal network
by the sim_operator role and test-automation clients. State-changing
calls follow 18.1 (idempotency key, problem+json errors).

| Method and path                                                               | Purpose                                                                  |
|-------------------------------------------------------------------------------|--------------------------------------------------------------------------|
| GET, POST, DELETE /sim/v1/rules                                               | Manage scenario rules (SIM-003)                                          |
| POST /sim/v1/overrides                                                        | Queue a one-off outcome for a reference (payout, enquiry, message, file) |
| POST /sim/v1/outages, DELETE /sim/v1/outages/{id}                             | Open or close an outage window for a provider profile                    |
| POST /sim/v1/mm/{profile}/c2b-payments                                        | A borrower pays to a paybill or till (single or batch)                   |
| POST /sim/v1/mm/{profile}/reversals                                           | Provider reverses an earlier transaction                                 |
| POST /sim/v1/bank/{profile}/credits, POST /sim/v1/bank/{profile}/bounces      | Borrower deposit or transfer; bounced deposit                            |
| GET /sim/v1/statements/{profile}/{account}?date=                              | Download a statement generated from the simulator ledger                 |
| GET /sim/v1/sms/outbox, GET /sim/v1/email/outbox                              | Inspect messages per MFI                                                 |
| GET /sim/v1/bot/inbox, GET /sim/v1/fiu/inbox, GET /sim/v1/crb/{profile}/inbox | Inspect submitted returns, STRs and bureau files                         |
| POST /sim/v1/bot/complaint-referrals, POST /sim/v1/crb/{profile}/disputes     | Inject a BoT complaint referral or a bureau dispute                      |
| POST /sim/v1/ins/claims/{id}/decision                                         | Insurer decides a claim (approve, partial, reject)                       |
| POST /sim/v1/lists/{list}/publish                                             | Publish a new sanctions or PEP list version                              |
| POST /sim/v1/clock/advance                                                    | Advance simulated time (Dev, Test, Demo only; SIM-007)                   |
| POST /sim/v1/reset?mfi=                                                       | Reset one MFI's simulator state to its seed                              |

Served at `/api/provider-sim/v1/...` (§18.1): `/sim/v1/X` above is `/api/provider-sim/v1/X`. Full list, derived SIM-006 paths and the provider-facing surfaces: `services/provider-sim/contracts/` (CC-005).


## Additions from decisions (binding)

### New APIs

| Service | Method and path | Purpose | Called by | Decision |
|---|---|---|---|---|
| aml | POST /aml/screenings; GET /aml/members/{id}/risk | Synchronous CDD screening and risk rating (FR-MEM-005) | customer-origination | D-02 |
| aml | GET /aml/members/{id}/eligibility-flag | Neutral refer_to_mlro flag for repeat-loan eligibility | customer-origination | D-21 |
| audit | POST /audit-records | Delivery endpoint for audit_outbox records; `Idempotency-Key` = `record_id` (unique across tenants) | cdc-relay | D-03 |
| audit | GET /audit-records?occurred_from&occurred_to&actor_id&action&entity_type&entity_id&source_service…; GET /audit-records/{recordId} | Cursor-paginated audit search for the token's MFI; AML_RESTRICTED records hidden from bot-examiner / external-auditor [Default] (G8) | web-workspace (internal-auditor, bot-examiner, external-auditor) | CC-004 (FR-SHR-072) |
| audit | POST /exports; GET /exports; GET /exports/{exportId} | Audit export (CSV or JSONL) with root-hash manifest, stored through documents | web-workspace | CC-004 (FR-SHR-072) |
| audit | GET /root-hashes; GET /root-hashes/{date}; POST/GET /root-hashes/{date}/verifications | Daily root hash, previous hash, WORM reference and verification result per MFI and day; starting a verification is internal-auditor only | web-workspace | CC-004 (FR-SHR-071) |
| documents | POST /documents (multipart); GET /documents?owner_type&owner_id&…; GET /documents/{id}; GET /documents/{id}/content?version=; POST/GET /documents/{id}/versions | Encrypted per-MFI document store with metadata (mfi_id, owner record, type, version, sha256, size, uploaded by, retention class), virus scan, image compression and size limits; owner-set read roles and clients | customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, institution-iam, migration-service, audit (upload, read); notifications (read when listed in `read_clients`); web-workspace (read, G8) | CC-006 (FR-SHR-060, FR-SHR-062) |
| documents | GET /retention-classes | Configured retention-class codes (NFR-RET-001, provisional until OI-06); whole list, not paginated | every caller of POST /documents and POST /renders | CC-006 (FR-SHR-060) |
| documents | POST /templates; GET /templates; GET /templates/{id}; GET /templates/{id}/versions; GET /templates/{id}/versions/{v}; POST /templates/{id}/versions/{v}:preview | Versioned bilingual templates, PLATFORM (sse-operator) and MFI (mfi-admin) scope, published only after an institution-iam approval task (D-24) | web-workspace (web-workspace#21); collections (read) | CC-006 (FR-SHR-061) |
| documents | POST /renders | Render a template (type, variant, language, optional pinned version, data) to a stored PDF/A document; returns the document and the template version used | customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, institution-iam, migration-service | CC-006 (FR-SHR-061) |
| exceptions-recon | POST /exceptions; GET /exceptions?...; POST /exceptions/{id}:assign, :resolve | Raise (relay dead-letters, sync callers), list and work exceptions | cdc-relay, web-workspace | D-04 |
| payment-tracker | POST /payments/inbound | Inbound C2B and bank credits from the hub | integration-hub | D-05 |
| payment-tracker | POST /payments/{ptxId}/evidence | Payout callbacks and status-query results from the hub | integration-hub | D-05 |
| integration-hub | POST /identity-verifications; POST /credit-enquiries (+ GET …/{operationId}/report) | IdentityVerification and CreditBureauEnquiry ports: provider-neutral result, outcome taxonomy, provider_mode | customer-origination | CC-008 (INT-001) |
| integration-hub | POST /credit-bureau-files (+ acceptance / rejection file); POST /credit-bureau-disputes/{disputeId}/resolution | CreditBureauFile port: monthly file (outcome by hub.SubmissionAcknowledged / Rejected, correlation id = operation_id) and the lender's dispute response to the bureau (FR-CMP-023) | compliance-reporting | CC-008 (INT-001) |
| integration-hub | POST /payouts; POST /payouts/{operationId}:status-query | Payout port; never resent on UNKNOWN, never queued; callbacks and status-query results also go to payment-tracker as evidence (D-05) | payment-tracker | CC-008 (INT-001, INT-010) |
| integration-hub | POST /collection-requests; POST /account-name-lookups; GET /statements?account&date | Collection (push payment request), AccountNameLookup, StatementFetch ports | collections, payment-tracker; customer-origination, payment-tracker; finance, payment-tracker | CC-008 (INT-001, D-05) |
| integration-hub | POST /sms-messages; POST /emails | Sms (final status by hub.SmsDeliveryReport) and Email ports | notifications | CC-008 (INT-001) |
| integration-hub | POST /regulatory-submissions; POST /fiu-submissions; POST /insurance-bordereaux; POST /insurance-claims | RegulatorySubmission, FiuSubmission (aml only), Insurance ports; outcome by hub.Submission* and hub.ClaimDecisionReceived | compliance-reporting; aml; loan-servicing | CC-008 (INT-001, D-06, D-13) |
| integration-hub | GET /screening-lists; GET /screening-lists/{listId}/versions/{version}/entries | ScreeningLists port (both cursor-paginated) | aml | CC-008 (INT-001) |
| integration-hub | GET /{port path}/{operationId} | Stored state of every port operation (no provider call) | the port's callers | CC-008 |
| integration-hub | POST /callbacks/{profile} | Signed provider callback intake per profile (store raw, verify, acknowledge within the profile deadline, dedupe on provider txn id, process asynchronously); no Idempotency-Key | provider-sim | CC-008 (INT-004) |
| integration-hub | GET/POST /bindings; GET/PATCH /bindings/{bindingId} | Adapter binding per MFI and capability (profile, mode, endpoint, credential reference, accounts); `live` rejected | sse-operator (web-workspace), institution-iam (onboarding stage 2) | CC-008 (INT-002) |
| integration-hub | GET /provider-profiles; GET /provider-profiles/{profile} | Provider profiles: timeouts, retryable operations, callback rules, finality rules (versioned) | payment-tracker (payment-tracker#04), any service | CC-008 (developer decision; FR-SHR-043, SIM-010) |
| rule-engine | POST /evaluate | Rule keys + facts (+ as_of) → decision ALLOW/BLOCK and, per rule, rule key, version, value, unit, origin (platform or MFI tightening), outcome VALUE/PASS/BLOCK, citation; p95 < 50 ms; no Idempotency-Key | customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, institution-iam, exceptions-recon, notifications, migration-service, sector-reports | CC-007 (FR-SHR-012, FR-SHR-013) |
| rule-engine | GET /rules; GET /rules/{key}; GET /rules/{key}/versions; GET /rules/{key}/versions/{v}; GET /rules/{key}/versions/{v}/explanation | Rule catalogue and versions (FR-SHR-010 fields); explain API citing the regulation in en/sw, also for ended versions | web-workspace (any user, G8); every service | CC-007 (FR-SHR-010, FR-SHR-013) |
| rule-engine | GET /upcoming-rules; GET /effective-rules | Approved future-dated versions with days remaining (countdown); the values the token's MFI is evaluated under | web-workspace (web-workspace#21); collections (dfa-sync bootstrap, D-12) | CC-007 (FR-SHR-014) |
| rule-engine | POST /rules; POST /rules/{key}/versions; PATCH /rules/{key}/versions/{v}; POST /rules/{key}/versions/{v}:submit, :discard | Rule definition and rule-version drafting and submission for approval by a second SSE compliance administrator through an institution-iam task (D-24) | web-workspace (SSE compliance administrators) | CC-007 (FR-SHR-010, FR-SHR-011) |
| rule-engine | POST /tightenings; GET /tightenings; GET /tightenings/{id} | MFI tightening (stricter values only, rules marked mfi_may_tighten; looser → RULE_BLOCKED), approved by a second mfi-admin through an institution-iam task | web-workspace (web-workspace#21) | CC-007 (FR-SHR-011) |
| customer-origination | POST /members/{id}:record-death | Record a death with certificate (maker-checker) | web-workspace | D-10 |
| customer-origination | POST /imports/{entity}?mode=dry-run|commit | Bulk import of members, groups, memberships, guarantors | migration-service | D-18 |
| customer-origination | GET/POST /members; POST /members:search; GET/PATCH /members/{id}; GET /members/{id}/identity, /contact; POST/GET /members/{id}/changes; GET /member-changes; POST /members/{id}:deactivate, :reactivate, :exit, :blacklist; POST/GET /members/{id}/documents | Member register, masked reads, audited clear identity, contact for notices, identity changes and blacklisting under maker-checker, member documents (via documents) | web-workspace; collections (dfa-sync); notifications, collections (`/contact`); loan-servicing, aml (reads) | CC-009 (FR-MEM-001, 002, 006, 007; G8) |
| customer-origination | POST /members/{id}/kyc/nida-verify; GET …/kyc/verifications; POST /members/{id}/phone-verifications; GET /members/{id}/readiness; POST /members/{id}:evaluate-readiness; GET /duplicate-suspicions; POST …/duplicate-suspicions/{sid}:resolve; GET /members/{id}/repeat-eligibility | NIDA e-KYC and phone check through the hub, readiness (KYC, duplicates, AML screening, consents), duplicate review, advisory repeat eligibility | web-workspace; collections (dfa-sync) | CC-009 (FR-MEM-003–006, 040, 041) |
| customer-origination | POST/GET /members/{id}/consents; GET …/consents/{cid}; POST …/consents/{cid}:withdraw; GET /members/{id}/consent-validity | Consent records with evidence and validity at a time | web-workspace; collections (dfa-sync); notifications (marketing consent, notifications#07) | CC-009 (FR-MEM-010, 011) |
| customer-origination | GET/POST /groups; GET/PATCH /groups/{id}; POST/GET /groups/{id}/members; POST …/members/{mid}:remove; POST/GET /groups/{id}/education-sessions; POST /groups/{id}:start-training, :recognise, :activate, :suspend, :reinstate, :dissolve | Groups, membership history, education sessions, group lifecycle | web-workspace; collections (dfa-sync) | CC-009 (FR-MEM-020–023) |
| customer-origination | GET/POST /products; GET /products/{id}; GET/POST /products/{id}/versions; GET/PATCH …/versions/{v}; POST …/versions/{v}:submit, :discard, :preview-ear; GET/POST /approval-matrices; GET/PATCH /approval-matrices/{id}; POST …:submit; GET/POST /price-publications; POST …/{id}:record-publication | Products and versions (activation under maker-checker, sample EAR), approval matrix, quarterly price publication | web-workspace (mfi-admin, product admin); loan-servicing, finance (reads) | CC-009 (FR-MEM-030–033, FR-ORG-030) |
| customer-origination | GET/POST /applications; GET/PATCH /applications/{id}; POST/GET …/member-applications; POST /applications/{id}:submit, :withdraw, :start-appraisal, :recommend, :approve, :refuse, :return, :cancel; GET …/decisions; GET /refusal-notices; GET /reports/processing-time | Application capture and the §16.1 lifecycle; approve / refuse / return staged against the institution-iam task | web-workspace; collections (dfa-sync, branch-manager level for decisions) | CC-009 (FR-ORG-001–004, 020–023, 030, 031, 058; G8) |
| customer-origination | POST/GET /applications/{id}/eligibility-checks; GET/PATCH …/appraisal; POST/GET …/crb-enquiries; GET …/crb-enquiries/{eid}; POST …/crb-outage-override; POST/GET …/guarantors; POST …/guarantors/{gid}:remove; POST/GET …/collateral-items; POST …/collateral-items/{cid}:remove; POST/GET …/documents | Eligibility, appraisal and capacity, CRB enquiry via the hub, guarantors, draft collateral, supporting documents | web-workspace; collections (dfa-sync) | CC-009 (FR-ORG-005, 006, 010–013) |
| customer-origination | POST /applications/{id}/documents/kfs:generate, agreement:generate, guarantor-disclosures:generate, refusal-letter:generate; POST …/documents/{did}:sign; POST …/refusal-notice:mark-handed-over | Disclosure generation through documents `POST /renders` and signing | web-workspace; collections (dfa-sync) | CC-009 (FR-ORG-021, 040–045) |
| customer-origination | POST/GET/PATCH /applications/{id}/payout; POST …/payout:verify-beneficiary, :release, :retry, :record-cash; GET /payouts | Payout transaction, beneficiary name check, release (maker-checker above the auto-release limit), retry, cash payout at branch | web-workspace; collections (dfa-sync) | CC-009 (FR-ORG-050–057) |
| customer-origination | GET /imports/{entity}/{importId}; POST /events | Import report read-back; chassis event inbox | migration-service; cdc-relay | CC-009 (D-18, D-30) |
| loan-servicing | POST /imports/{entity}?mode=dry-run|commit | Bulk import of loans (history or balance mode), collateral, liabilities | migration-service | D-18 |
| finance | POST /imports/{entity}?mode=dry-run|commit | Opening trial balance, bank accounts | migration-service | D-18, CC-010 (one call per trial balance; commit posts the opening journal synchronously, approval in migration-service) |
| finance | GET /gl/chart-template; GET/POST /gl/accounts; GET/PATCH /gl/accounts/{id}; POST /gl/accounts/{id}:deactivate; GET /gl/accounts/{id}/ledger; GET /gl/trial-balance?period=&branch_id&level | Chart of accounts (template, sub-accounts, BoT mapping code, capital / liquidity tags), account ledger, trial balance | web-workspace; compliance-reporting, migration-service (reads) | CC-010 (FR-FIN-001–003, 050; G8) |
| finance | POST /attachments; GET/POST /journals; GET /journals/{id}; POST /journals/{id}:reverse; GET /journal-requests; GET /journal-requests/{id} | Posted journals, manual journals (attachment, maker-checker, second approval on control accounts, finance lead + CEO for the adjustment period), reversal + replacement | web-workspace; compliance-reporting (reads) | CC-010 (FR-FIN-011, 013, 014, 051; G8) |
| finance | GET/POST /posting-rules; GET /posting-rules/{id}; GET/POST /posting-rules/{id}/versions; GET …/versions/{v}; GET /pending-postings; GET /pending-postings/{id}; POST …:retry, :request-close-approval | Versioned posting rules under maker-checker; pending postings | web-workspace | CC-010 (FR-FIN-010, 012) |
| finance | GET/POST /bank-accounts; GET/PATCH /bank-accounts/{id}; POST /statements:import (multipart upload or JSON hub fetch); GET /statements; GET /statements/{id}; GET /statements/{id}/lines; GET /reconciliation-items; GET …/{id}; POST …:assign, :match, :approve-open; GET /reconciliation-matches; GET …/{id}; POST …:unlock; GET/POST /control-runs; GET /control-runs/{id}; POST /control-runs/{id}/results/{rid}:approve-open | Bank and wallet accounts, statement import, auto- and manual matching, reconciliation items, daily controls and critical breaks | web-workspace; compliance-reporting (control reads) | CC-010 (FR-FIN-020–023) |
| finance | GET /provision-rates; GET/POST /provision-runs; GET /provision-runs/{id}; GET …/lines; GET/POST /capital-snapshots; GET …/{id}; GET/POST /liquidity-snapshots; GET …/{id}; GET /liquidity/maturity-profile; GET /capital/distribution-status; GET /capital-restoration-cases; GET/PATCH …/{id}; POST …:submit-plan, :close | Provisioning, capital and liquidity monitoring, restoration cases, dividend block, borrowing maturities | web-workspace; compliance-reporting | CC-010 (FR-FIN-030, 031, 040–042, 061) |
| finance | GET /periods; GET /periods/{id}; POST /periods/{id}:reopen (always refused); GET /periods/{id}/close-runs; GET /close-runs/{id}; POST /close-runs/{id}:recheck; GET /financial-years; GET /financial-years/{year}; POST /financial-years/{year}:close; GET/POST /financial-statements; GET …/{id}; GET/POST …/{id}/exports | Periods, PeriodClose runs, year-end close, financial statements and auditor exports | web-workspace; compliance-reporting | CC-010 (FR-FIN-050–053) |
| finance | GET/POST /vouchers; GET /vouchers/{id}; POST /vouchers/{id}:reverse; GET/POST /lenders; GET/PATCH /lenders/{id}; GET/POST /funding-facilities; GET/PATCH /funding-facilities/{id}; GET/POST …/{id}/drawdowns; GET/POST …/{id}/repayments | Expense and other-income vouchers; borrowings and funding | web-workspace; compliance-reporting (facility reads) | CC-010 (FR-FIN-060, 061) |
| finance | GET /imports/{entity}/{importId}; POST /events | Import report read-back; chassis event inbox | migration-service; cdc-relay | CC-010 (D-18, D-30) |
| institution-iam | POST /imports/{entity}?mode=dry-run|commit | Branches, centres, staff | migration-service | D-18 |
| institution-iam | POST /devices/enrolment-codes; POST /devices:register; POST /devices/{id}:block | DFA device identity, binding, revocation | web-workspace, dfa-mobile | D-11 |
| institution-iam | POST /tasks; GET /tasks/inbox; POST /tasks/{id}:decide | Generic maker-checker tasks and the single inbox | all business services, web-workspace | D-24 |
| institution-iam | POST /portfolio-transfers; POST /portfolio-transfers/{id}:ack | Start a transfer; owners acknowledge it was applied | web-workspace; customer-origination, loan-servicing, collections | D-22 |
| institution-iam | GET /tenant-directory/{mfiId}; GET /tenant-directory?min_level=&service=; GET /tenant-directory/{mfiId}/placement-history | Tenant directory: status, posting_allowed and placement per MFI for the calling service; list of placements | smss-chassis (every service's tenant resolver and MFI status cache); cdc-relay (one replication slot per database from the placement list, cdc-relay#05) | CC-003 (FR-PLT-003, FR-PLT-010, CR #1, CR #12, G3) |
| institution-iam | POST /mfi-register/imports; GET /mfi-register/entries; POST /mfis; GET /mfis; POST /mfis/{mfiId}:suspend, :lift-suspension; /mfis/{mfiId}/onboarding…, /opening-balance-certificate…, /takeovers, /exit…, /tenancy-moves | MFI register, admission, onboarding and certification, suspension, take-over, exit, tenancy move | web-workspace (SSE screens) | CC-003 (FR-PLT-001–004, FR-PLT-013, FR-PLT-020–022, FR-PLT-030–032) |
| institution-iam | GET /reference-data/{table}; GET /calendar/holidays; GET /calendar/working-days/{date}; GET /calendar/roll | Platform reference data, holiday calendar, working-day check and due-date roll | every service, web-workspace | CC-003 (FR-PLT-014, FR-INS-020, FR-INS-021) |
| institution-iam | /profile; /regions; /branches (+ :relocate, :close, /closures); /centres; /staff (+ :deactivate); /devices; /governance/…; /lending-policies (+ /in-force); /bot-submissions (+ :submit, :record-decision) | Institution profile, organisation tree, staff, devices, governance and lending policy registers, BoT submissions (cursor-paginated lists, G8) | web-workspace; services reading the org tree or policy in force | CC-003 (FR-INS-001–004, FR-INS-010–013) |
| institution-iam | GET /branch-days; GET /branch-days/{date}; POST /branch-days/{date}:reopen; GET /branch-day-exceptions | Branch-day reads, reopen, carried exceptions | web-workspace, finance | CC-003 (FR-INS-030–035) |
| institution-iam | GET /tasks; GET /tasks/{id}; GET/POST /delegations; POST /delegations/{id}:revoke; GET /portfolio-transfers… | Task search and delegation; transfer reads | every business service, web-workspace | CC-003 (FR-SHR-030, FR-SHR-031, FR-INS-004) |
| institution-iam | GET /access-reviews…; GET /usage-statements…; GET/POST /usage-pricing | Quarterly access review; monthly usage statement and pricing | web-workspace | CC-003 (FR-SHR-024, FR-PLT-040, D-23) |
| collections | GET /branch-days/{branchId}/{date}/close-readiness | Close-check data for branch-day close | institution-iam | D-20 |
| collections | GET /officers/{id}/pending-sync | Whether an officer's device has unsynced items | institution-iam | D-22 |

### New events

| Event | Producer | Consumers | Key payload | Decision |
|---|---|---|---|---|
| customer.MemberRegistered | customer-origination | notifications, collections | member, language, branch, officer, origin (no welcome notice for `import`) — schema `customer-origination/events/MemberRegistered.json` | D-01, D-12, CC-009 |
| customer.MemberUpdated | customer-origination | collections | member, changed fields (non-sensitive), version — schema `customer-origination/events/MemberUpdated.json` | D-12, CC-009 |
| customer.GroupChanged | customer-origination | collections, loan-servicing | group, centre, memberships, joint liability — schema `customer-origination/events/GroupChanged.json` | D-12, CC-009 |
| customer.MemberDeceased | customer-origination | loan-servicing, collections, notifications | member, date of death, certificate doc ref — schema `customer-origination/events/MemberDeceased.json` | D-10, CC-009 |
| origination.ApplicationReceived | customer-origination | notifications | application, member, channel — schema `customer-origination/events/ApplicationReceived.json` | D-01, CC-009 |
| loan.InstalmentDueSoon | loan-servicing | notifications | loan, due date, amount due | D-01 |
| loan.StatementGenerated | loan-servicing | notifications | loan, month, document ref, balance | D-01 |
| loan.CollateralReleased | loan-servicing | notifications, compliance-reporting | collateral, loan, released on | D-01 |
| loan.DuePositionCalculated | loan-servicing | collections | branch, business date, per-loan due today / arrears / payoff / last payment / next 7 days / flags | D-07, D-12 |
| loan.DeathRecorded | loan-servicing | collections, notifications, compliance-reporting | loan, member, date, insured | D-10 |
| loan.LiabilityMovement | loan-servicing | finance, compliance-reporting | liability type, movement (receive, refund, transfer, overpayment), amount, member, loan | D-08 |
| loan.RecoveryReceived | loan-servicing | finance, compliance-reporting | loan, amount, value date | D-08 |
| loan.CollateralDisposalSettled | loan-servicing | finance, compliance-reporting | collateral, proceeds, costs, applied to loan, refund to borrower | D-08 |
| loan.FeeWaived | loan-servicing | finance, compliance-reporting | loan, fee type, amount, approver | D-08 |
| loan.InsuranceEnrolled | loan-servicing | finance, compliance-reporting | loan, policy, cover, premium basis | D-13 |
| loan.InsurancePremiumCharged | loan-servicing | finance | loan, premium amount, insurer | D-13 |
| loan.InsurancePremiumRemitted | loan-servicing | finance | insurer, period, amount, bordereau ref | D-13 |
| loan.InsuranceClaimOpened | loan-servicing | compliance-reporting, notifications | claim, loan, cause | D-13 |
| loan.InsuranceClaimDecided | loan-servicing | compliance-reporting, notifications, finance | claim, decision, amount | D-13 |
| loan.InsuranceProceedsApplied | loan-servicing | finance, compliance-reporting | claim, amount applied, surplus to estate | D-13 |
| collections.ReceiptSuspended | collections | finance | receipt, amount, channel, value date | D-08 |
| collections.SuspenseResolved | collections | finance | receipt, linked loan, approver | D-08 |
| collections.SuspenseRefunded | collections | finance | receipt, refund ptx_id | D-08 |
| collections.BankDepositRecorded | collections | finance | branch, officer, amount, deposit slip ref | D-08 |
| collections.AttendanceSummarised | collections | customer-origination | member, month, meetings held, attended | D-21 |
| compliance.ComplaintOpened | compliance-reporting | collections, customer-origination, loan-servicing | complaint, member, loan, disputed amount | D-07, D-21 |
| compliance.ComplaintResolved | compliance-reporting | collections, customer-origination, loan-servicing | complaint, outcome | D-07, D-21 |
| compliance.ComplaintAcknowledged | compliance-reporting | notifications | complaint, acknowledgement number, SLA due | D-01 |
| compliance.ComplaintDecided | compliance-reporting | notifications | complaint, decision letter ref, BoT referral right | D-01 |
| payments.InboundPaymentRecorded | payment-tracker | collections | ptx_id, provider txn id, receiving account, payer, amount, value date | D-05 |
| payments.PaymentSettled | payment-tracker | finance, customer-origination, loan-servicing, collections | ptx_id, purpose, amount, evidence source, value date | D-08 |
| payments.PaymentReversed | payment-tracker | finance, loan-servicing, collections | ptx_id, purpose, reversal evidence | D-08 |
| hub.CrbDisputeReceived | integration-hub | compliance-reporting | bureau, dispute ref, subject — schema `integration-hub/events/CrbDisputeReceived.json` | D-06, CC-008 |
| hub.ComplaintReferralReceived | integration-hub | compliance-reporting | BoT ref, complainant, details — schema `integration-hub/events/ComplaintReferralReceived.json` | D-06, CC-008 |
| hub.SubmissionAcknowledged | integration-hub | compliance-reporting, aml, loan-servicing | port, correlation id, ack ref — schema `integration-hub/events/SubmissionAcknowledged.json` | D-06, CC-008 |
| hub.SubmissionRejected | integration-hub | compliance-reporting, aml, loan-servicing | port, correlation id, reason, rejection file ref — schema `integration-hub/events/SubmissionRejected.json` | D-06, CC-008 |
| hub.ClaimDecisionReceived | integration-hub | loan-servicing | insurer, claim ref, decision, amount — schema `integration-hub/events/ClaimDecisionReceived.json` | D-06, D-13, CC-008 |
| hub.ScreeningListPublished | integration-hub | aml | list, version, entries ref — schema `integration-hub/events/ScreeningListPublished.json` | D-06, CC-008 |
| hub.SmsDeliveryReport | integration-hub | notifications | message id, final status, delivered at — schema `integration-hub/events/SmsDeliveryReport.json` | D-06, CC-008 |
| hub.PaymentReversalReported | integration-hub | payment-tracker | provider, provider txn id, reason (reversal, bounced deposit) — schema `integration-hub/events/PaymentReversalReported.json` | D-06, CC-008 |
| institution.DeviceEnrolled | institution-iam | collections | device, user, public key, app version | D-11 |
| institution.DeviceBlocked | institution-iam | collections | device, reason, blocked at | D-11 |
| institution.CentreChanged | institution-iam | collections, customer-origination | centre, branch, officer, meeting schedule | D-12 |
| institution.PortfolioTransferred | institution-iam | customer-origination, loan-servicing, collections | transfer id, centres, from/to officer and branch, effective date | D-22 |
| institution.TaskDecided | institution-iam | customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, rule-engine | task, business key, decision, approver, comment | D-24 |
| institution.MfiStatusChanged | institution-iam | every service (via the smss-chassis MFI status guard, smss-chassis#17) | status (active / suspended / under_management / read_only / exited), lifecycle status, posting_allowed, effective time, reason code — schema `institution-iam/events/MfiStatusChanged.json` | CC-003 (G3) |
| institution.TenantPlacementChanged | institution-iam | every service (via the smss-chassis tenant directory cache); cdc-relay (adds or drops level 3 replication slots, cdc-relay#05) | level, cluster, database, schema suffix, per-service schemas, effective from, reason — schema `institution-iam/events/TenantPlacementChanged.json` | CC-003 (CR #1, FR-PLT-013) |
| rule.RuleVersionApproved | rule-engine | collections | rule key, version, effective from, effective value and origin (platform or MFI tightening), jurisdiction, provider types, pending confirmation — one event per MFI whose rule value changes — schema `rule-engine/events/RuleVersionApproved.json` | D-12, CC-007 |
| documents.TemplatePublished | documents | collections | template, variant, language, version, scope, body digest — one event per MFI whose effective template changed — schema `documents/events/TemplatePublished.json` | D-12, CC-006 |
| exception.Raised / exception.Resolved | any service (via smss-chassis) | exceptions-recon | type, severity, source service and record, owner role, SLA — schemas `smss-chassis/events/ExceptionRaised.json`, `ExceptionResolved.json` | D-04 |
| exceptions.StatusChanged | exceptions-recon | finance, institution-iam, raising service | exception, status, severity, blocks close | D-04 |
| platform.UsageReported | every service (via smss-chassis) | institution-iam | mfi, meter, quantity, date, tariff profile — schema `smss-chassis/events/UsageReported.json` | D-23 |
| audit record (audit_outbox) | every service (via smss-chassis) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Ports

No DeviceIntegrity port: FR-DFA-004 is deferred (D-26).
