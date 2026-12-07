# customer-origination – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| POST /members, GET /members/{id}, POST /members/{id}/kyc/nida-verify | Register and verify member |
| POST /members/{id}/consents | Record consent |
| POST /groups, POST /groups/{id}/members | Groups |
| GET /products, POST /products/{id}/versions | Products (admin) |
| POST /applications, POST /applications/{id}:submit, :recommend, :approve, :refuse | Application lifecycle |
| POST /applications/{id}/crb-enquiries | CRB enquiry via hub |
| POST /applications/{id}/documents/kfs:generate, .../agreement:generate, .../{docId}:sign | Disclosure and signing |
| POST /applications/{id}/payout:release | Start LoanPayout workflow |

Base path: `/api/customer-origination/v1/...`. The SRS lists **key** endpoints only; the full published contract is below (CC-009).

## Published contract files (CC-009)

| File | What it holds |
|---|---|
| `contracts/openapi.yaml` | OpenAPI 3.1, base path `/api/customer-origination/v1`, API version 1.0.0: 115 operations, problem-code catalogue `components.x-problem-codes`, §16.1 guard map `components.x-transition-guards`, `x-callers` per operation |
| `contracts/events/MemberRegistered.json`, `MemberUpdated.json`, `MemberReady.json`, `GroupChanged.json`, `MemberDeceased.json`, `ProductVersionApproved.json`, `ApplicationReceived.json`, `ApplicationRefused.json`, `LoanApproved.json`, `PayoutConfirmed.json` | One JSON Schema 2020-12 per event, `allOf` the smss-chassis §18.3 envelope (CC-001), `event_version` 1, `source` customer-origination |
| `contracts/events/examples/*.example.json` | One example per event; each validates against its schema |
| `contracts/reporting-view.yaml` | D-09 reporting view version 1: 18 tenant tables without personal identifiers, contact data, GPS, free text or AML data |

### Endpoints (CC-009)

Conventions (details in `info.description` of the OpenAPI): tenant from the token only, a body `mfi_id` is refused with `400 MFI_ID_NOT_ACCEPTED`; `Idempotency-Key` on every state-changing POST and PATCH (not on `POST /events`, `POST /members:search`, `…:preview-ear`); `If-Match` with `row_version` on every PATCH and on draft `:submit` / `:discard` (`428 IF_MATCH_REQUIRED`, `412 VERSION_CONFLICT`); RFC 9457 problem+json with a stable `code`; cursor lists `?limit&cursor` (1..500, default 50); money as two-decimal strings, rates as decimal-fraction strings (≤ 6 decimals); no DELETE. Maker-checker actions raise an institution-iam task (D-24) and answer `202`; the decision arrives as `institution.TaskDecided` and is re-checked (tenant, task id, still pending, approver ≠ maker, guard) before it takes effect. NIDA, TIN, alternative ID and MSISDN are masked everywhere except `GET /members/{id}/identity` (audited) and `GET /members/{id}/contact`; AML outcomes and risk ratings are never returned.

| Method and path | Purpose | Callers |
|---|---|---|
| POST /members | Register a member (individual or business) | web-workspace (branch staff); collections (dfa-sync); migration-service uses POST /imports/members instead |
| GET /members | List and search members | web-workspace; collections, loan-servicing, notifications (service clients) |
| POST /members:search | Find members by NIDA number or MSISDN | web-workspace |
| GET /members/{memberId} | Get a member | web-workspace; collections, loan-servicing, notifications, aml (service clients) |
| PATCH /members/{memberId} | Change non-identity member data | web-workspace (branch staff); collections (dfa-sync) |
| GET /members/{memberId}/identity | Get a member's identity data in clear | web-workspace (field officer, branch manager, compliance within data scope) |
| GET /members/{memberId}/contact | Get a member's contact data for notices | notifications; collections |
| POST /members/{memberId}/changes | Request an identity-field change (maker-checker) | web-workspace (branch staff); collections (dfa-sync) |
| GET /members/{memberId}/changes | List a member's identity-change requests | web-workspace |
| GET /member-changes | Search member change requests | web-workspace |
| POST /members/{memberId}/kyc/nida-verify | Verify the NIDA number through the hub | web-workspace (branch staff); collections (dfa-sync) |
| GET /members/{memberId}/kyc/verifications | List KYC verifications of a member | web-workspace |
| POST /members/{memberId}/phone-verifications | Verify the member's MSISDN | web-workspace (branch staff); collections (dfa-sync) |
| GET /members/{memberId}/readiness | Readiness checklist of a member | web-workspace; collections (dfa-sync) |
| POST /members/{memberId}:evaluate-readiness | Run the readiness checks | web-workspace (branch staff); collections (dfa-sync) |
| GET /members/{memberId}/duplicate-suspicions | Suspected duplicates of a member | web-workspace |
| GET /duplicate-suspicions | Duplicate review queue | web-workspace |
| POST /members/{memberId}/duplicate-suspicions/{suspicionId}:resolve | Resolve a suspected duplicate (maker-checker) | web-workspace (branch manager) |
| POST /members/{memberId}:deactivate | Deactivate a member | web-workspace (branch manager) |
| POST /members/{memberId}:reactivate | Reactivate an inactive member | web-workspace (branch manager) |
| POST /members/{memberId}:exit | Record that a member left the MFI | web-workspace (branch manager) |
| POST /members/{memberId}:blacklist | Blacklist a member (internal, maker-checker) | web-workspace (branch manager) |
| POST /members/{memberId}:record-death | Record a member's death with certificate (maker-checker) | web-workspace (branch staff) |
| POST /members/{memberId}/documents | Upload a member document | web-workspace (branch staff); collections (dfa-sync) |
| GET /members/{memberId}/documents | List a member's documents | web-workspace |
| GET /members/{memberId}/repeat-eligibility | Latest repeat-loan eligibility of a member | web-workspace; collections (dfa-sync) |
| POST /members/{memberId}/consents | Record a consent | web-workspace (branch staff); collections (dfa-sync) |
| GET /members/{memberId}/consents | List a member's consents | web-workspace |
| GET /members/{memberId}/consents/{consentId} | Get a consent | web-workspace; compliance-reporting |
| POST /members/{memberId}/consents/{consentId}:withdraw | Record a consent withdrawal | web-workspace (branch staff); collections (dfa-sync) |
| GET /members/{memberId}/consent-validity | Is a valid consent of a type held at a time? | web-workspace; notifications; collections |
| POST /groups | Form a group | web-workspace (branch staff); collections (dfa-sync) |
| GET /groups | List and search groups | web-workspace; collections, loan-servicing (service clients) |
| GET /groups/{groupId} | Get a group | web-workspace; collections, loan-servicing |
| PATCH /groups/{groupId} | Change a group | web-workspace (branch staff); collections (dfa-sync) |
| POST /groups/{groupId}/members | Add a member to a group | web-workspace (branch staff); collections (dfa-sync) |
| GET /groups/{groupId}/members | List a group's memberships | web-workspace; collections |
| POST /groups/{groupId}/members/{memberId}:remove | End a membership | web-workspace (branch staff); collections (dfa-sync) |
| POST /groups/{groupId}/education-sessions | Record a financial education session | web-workspace (branch staff); collections (dfa-sync) |
| GET /groups/{groupId}/education-sessions | List a group's education sessions | web-workspace |
| POST /groups/{groupId}:start-training | Group lifecycle: forming → training | web-workspace (branch manager; field officer for start-training); collections (dfa-sync) |
| POST /groups/{groupId}:recognise | Group lifecycle: training → recognised | web-workspace (branch manager; field officer for start-training); collections (dfa-sync) |
| POST /groups/{groupId}:activate | Group lifecycle: recognised → active | web-workspace (branch manager; field officer for start-training); collections (dfa-sync) |
| POST /groups/{groupId}:suspend | Group lifecycle: active → suspended | web-workspace (branch manager; field officer for start-training); collections (dfa-sync) |
| POST /groups/{groupId}:reinstate | Group lifecycle: suspended → active | web-workspace (branch manager; field officer for start-training); collections (dfa-sync) |
| POST /groups/{groupId}:dissolve | Group lifecycle: forming, training, recognised, active, suspended → dissolved | web-workspace (branch manager; field officer for start-training); collections (dfa-sync) |
| POST /products | Define a loan product | web-workspace (mfi-admin) |
| GET /products | List products | web-workspace; loan-servicing, finance, collections (service clients) |
| GET /products/{productId} | Get a product | web-workspace; loan-servicing, finance, collections |
| POST /products/{productId}/versions | Draft a new product version | web-workspace (mfi-admin) |
| GET /products/{productId}/versions | List product versions | web-workspace; loan-servicing, finance, collections |
| GET /products/{productId}/versions/{version} | Get a product version | web-workspace; loan-servicing, finance, collections |
| PATCH /products/{productId}/versions/{version} | Change a draft product version | web-workspace (mfi-admin, the version's maker) |
| POST /products/{productId}/versions/{version}:submit | Submit a product version for activation (maker-checker) | web-workspace (mfi-admin, the version's maker) |
| POST /products/{productId}/versions/{version}:discard | Discard a draft product version | web-workspace (mfi-admin, the version's maker) |
| POST /products/{productId}/versions/{version}:preview-ear | Preview the EAR and schedule for a sample loan | web-workspace |
| POST /approval-matrices | Draft an approval matrix | web-workspace (mfi-admin) |
| GET /approval-matrices | List approval matrices | web-workspace |
| GET /approval-matrices/{approvalMatrixId} | Get an approval matrix | web-workspace |
| PATCH /approval-matrices/{approvalMatrixId} | Change a draft approval matrix | web-workspace (mfi-admin, the maker) |
| POST /approval-matrices/{approvalMatrixId}:submit | Submit an approval matrix for activation (maker-checker) | web-workspace (mfi-admin, the maker) |
| POST /price-publications | Generate the quarterly rate and fee schedule | web-workspace (mfi-admin) |
| GET /price-publications | List price publications | web-workspace; compliance-reporting |
| GET /price-publications/{publicationId} | Get a price publication | web-workspace; compliance-reporting |
| POST /price-publications/{publicationId}:record-publication | Record the publication date | web-workspace (mfi-admin) |
| POST /applications | Start a loan application | web-workspace (branch staff); collections (dfa-sync); api clients of the MFI |
| GET /applications | List and search applications | web-workspace; collections (dfa-sync) |
| GET /applications/{applicationId} | Get an application | web-workspace; collections (dfa-sync); loan-servicing, payment-tracker, notifications, compliance-reporting (service clients) |
| PATCH /applications/{applicationId} | Change a draft application | web-workspace (branch staff); collections (dfa-sync) |
| POST /applications/{applicationId}/member-applications | Add a member request to a group application | web-workspace (branch staff); collections (dfa-sync) |
| GET /applications/{applicationId}/member-applications | List the member requests of a group application | web-workspace; collections (dfa-sync) |
| POST /applications/{applicationId}:submit | Submit an application (draft → submitted) | web-workspace (branch staff); collections (dfa-sync) |
| POST /applications/{applicationId}:withdraw | Withdraw an application on the applicant's request | web-workspace (branch staff); collections (dfa-sync) |
| POST /applications/{applicationId}:start-appraisal | Start appraisal (submitted → in_appraisal) | web-workspace (appraiser: branch staff, credit officer); collections (dfa-sync) |
| POST /applications/{applicationId}:recommend | Recommend for approval (in_appraisal → pending_approval) | web-workspace (appraiser); collections (dfa-sync) |
| POST /applications/{applicationId}:approve | Approve or approve with changes (pending_approval → approved) | web-workspace (approver roles: branch manager, regional manager, credit approver / credit committee; MFA); collections (dfa-sync) (branch-manager level only) |
| POST /applications/{applicationId}:refuse | Refuse with a coded reason (pending_approval → refused) | web-workspace (approver roles: branch manager, regional manager, credit approver / credit committee; MFA); collections (dfa-sync) (branch-manager level only) |
| POST /applications/{applicationId}:return | Return an application to draft | web-workspace (approver roles: branch manager, regional manager, credit approver / credit committee; MFA); web-workspace (appraiser); collections (dfa-sync) |
| POST /applications/{applicationId}:cancel | Cancel an approved, unpaid or reversed loan (maker-checker) | web-workspace (branch manager) |
| GET /applications/{applicationId}/decisions | List the decisions of an application | web-workspace |
| POST /applications/{applicationId}/eligibility-checks | Run the eligibility check without a transition | web-workspace (appraiser); collections (dfa-sync) |
| GET /applications/{applicationId}/eligibility-checks | Eligibility results of an application | web-workspace; collections (dfa-sync) |
| GET /applications/{applicationId}/appraisal | Get the appraisal record and capacity figures | web-workspace; collections (dfa-sync) |
| PATCH /applications/{applicationId}/appraisal | Record or change the appraisal | web-workspace (appraiser); collections (dfa-sync) |
| POST /applications/{applicationId}/crb-enquiries | Run a CRB enquiry through the hub | web-workspace (appraiser); collections (dfa-sync) |
| GET /applications/{applicationId}/crb-enquiries | List CRB enquiries of an application | web-workspace; collections (dfa-sync) |
| GET /applications/{applicationId}/crb-enquiries/{enquiryId} | Get a CRB enquiry | web-workspace; collections (dfa-sync) |
| POST /applications/{applicationId}/crb-outage-override | Record a CRB outage override | web-workspace (approver roles: branch manager, regional manager, credit approver / credit committee; MFA) |
| POST /applications/{applicationId}/guarantors | Add a guarantor | web-workspace (branch staff); collections (dfa-sync) |
| GET /applications/{applicationId}/guarantors | List guarantors | web-workspace; collections (dfa-sync) |
| POST /applications/{applicationId}/guarantors/{guarantorId}:remove | Remove a guarantor | web-workspace (branch staff); collections (dfa-sync) |
| POST /applications/{applicationId}/collateral-items | Add a draft collateral item | web-workspace (branch staff); collections (dfa-sync) |
| GET /applications/{applicationId}/collateral-items | List draft collateral items | web-workspace; collections (dfa-sync); loan-servicing |
| POST /applications/{applicationId}/collateral-items/{collateralItemId}:remove | Remove a draft collateral item | web-workspace (branch staff); collections (dfa-sync) |
| POST /applications/{applicationId}/documents | Upload a supporting document | web-workspace (branch staff); collections (dfa-sync) |
| GET /applications/{applicationId}/documents | List supporting and disclosure documents | web-workspace; collections (dfa-sync) |
| POST /applications/{applicationId}/documents/kfs:generate | Generate the key facts statement | web-workspace (branch staff); collections (dfa-sync) |
| POST /applications/{applicationId}/documents/agreement:generate | Generate the loan agreement | web-workspace (branch staff); collections (dfa-sync) |
| POST /applications/{applicationId}/documents/guarantor-disclosures:generate | Generate guarantor disclosures | web-workspace (branch staff); collections (dfa-sync) |
| POST /applications/{applicationId}/documents/refusal-letter:generate | Generate the printable refusal letter | web-workspace (branch staff) |
| POST /applications/{applicationId}/documents/{documentId}:sign | Record a signature on a generated document | web-workspace (branch staff); collections (dfa-sync) |
| POST /applications/{applicationId}/refusal-notice:mark-handed-over | Mark the refusal letter as handed over | web-workspace (branch staff); collections (dfa-sync) |
| GET /refusal-notices | Refusal notice clocks | web-workspace |
| POST /applications/{applicationId}/payout | Create the payout transaction | web-workspace (branch manager, accountant: payout instruction C) |
| GET /applications/{applicationId}/payout | Get the payout of an application | web-workspace; payment-tracker, loan-servicing (service clients) |
| PATCH /applications/{applicationId}/payout | Correct the payout beneficiary before release | web-workspace (branch manager, accountant) |
| POST /applications/{applicationId}/payout:verify-beneficiary | Run the beneficiary name check | web-workspace (branch manager, accountant) |
| POST /applications/{applicationId}/payout:release | Release the payout (contracted → payout_pending) | web-workspace (branch manager, accountant: maker) |
| POST /applications/{applicationId}/payout:retry | Operator retry of a payout attempt | web-workspace (branch manager, accountant) |
| POST /applications/{applicationId}/payout:record-cash | Record a cash payout at the branch | web-workspace (cashier / accountant) |
| GET /payouts | List payouts | web-workspace; payment-tracker |
| GET /reports/processing-time | Processing time against the lending-policy target | web-workspace; compliance-reporting |
| POST /imports/{entity} | Bulk import (dry-run or commit) | migration-service |
| GET /imports/{entity}/{importId} | Get an import report | migration-service |
| POST /events | Event inbox (cdc-relay) | cdc-relay |

**Why the endpoints beyond the ticket's list exist**

- Lists and searches (`GET /members`, `/groups`, `/applications`, `/payouts`, `/member-changes`, `/duplicate-suspicions`, `/refusal-notices`, `/price-publications`, `/approval-matrices`, `GET /products/{id}/versions`): workspace queues and searches of web-workspace#05–#08, derived per proposal G8 because web-workspace#01 has no screen map yet (open item).
- `GET /members/{id}/contact`: notifications#03 needs the member's phone and language at send time; events never carry the MSISDN.
- `GET /members/{id}/identity`: the clear identifiers for the authorised screen (FR-MEM-001), audited as a sensitive read.
- `POST /members/{id}/changes`: FR-MEM-007 identity changes under maker-checker; non-identity data uses `PATCH`.
- `/phone-verifications`, `:evaluate-readiness`, `/readiness`, duplicate review: FR-MEM-003…006.
- Group lifecycle commands and `/education-sessions`: FR-MEM-021 states and the training gate.
- Product version `:submit` / `:discard` / `:preview-ear`, `/approval-matrices`, `/price-publications`: FR-MEM-031…033 and FR-ORG-030.
- `:withdraw`, `:start-appraisal`, `:return`, `:cancel`, `/decisions`, `/eligibility-checks`, `/appraisal`, `/crb-outage-override`, `/guarantors`, `/collateral-items`, application `/documents`, `/member-applications`: the §16.1 transitions and FR-ORG-001…013, 020…022, 058 that the key-endpoint list omits.
- Guarantor disclosure and refusal letter generation, `refusal-notice:mark-handed-over`: FR-ORG-021, FR-ORG-043.
- Payout `POST/GET/PATCH /applications/{id}/payout`, `:verify-beneficiary`, `:retry`, `:record-cash`: FR-ORG-050…057 (the ticket's `payout:release` alone cannot capture the beneficiary, the name check or cash payout).
- `GET /reports/processing-time`: FR-ORG-023.
- `GET /imports/{entity}/{importId}`: the D-18 dry-run report read back by migration-service.
- `POST /events`: the smss-chassis inbox for cdc-relay.

### Problem codes

Catalogue in `components.x-problem-codes` (status, when, source). Chassis codes (`VALIDATION_FAILED`, `IDEMPOTENCY_*`, `IF_MATCH_REQUIRED`, `VERSION_CONFLICT`, `INVALID_TRANSITION`, `RULE_BLOCKED`, `SOD_VIOLATION`, …), institution-iam codes (`MFI_SUSPENDED`, `MFI_READ_ONLY`, `POSTING_NOT_ALLOWED`), documents codes passed through (`DOCUMENT_INFECTED`, `DOCUMENT_TOO_LARGE`, `IMAGE_NOT_COMPRESSIBLE`, `CONTENT_HASH_MISMATCH`, `TEMPLATE_NOT_FOUND`, `RENDER_FAILED`) and the codes this service owns. Each §16.1 guard failure has its own code; `components.x-transition-guards` maps every transition (from, command, to, endpoint) to its codes:

| From | Command | To | Guard failure codes |
|---|---|---|---|
| — | create | draft | `MEMBER_NOT_READY`, `DUPLICATE_REVIEW_OPEN`, `PRODUCT_VERSION_NOT_ACTIVE`, `GROUP_NOT_ACTIVE`, `AMOUNT_OUT_OF_RANGE`, `RULE_BLOCKED` |
| draft | submit | submitted | `REG38_FIELDS_INCOMPLETE`, `CREDIT_CONSENT_MISSING`, `GROUP_APPROVAL_MISSING`, `AMOUNT_OUT_OF_RANGE` |
| submitted | start appraisal | in_appraisal | `ELIGIBILITY_FAILED`, `RULE_BLOCKED` |
| in_appraisal | recommend | pending_approval | `APPRAISAL_INCOMPLETE`, `CRB_REPORT_MISSING`, `DSR_LIMIT_EXCEEDED`, `GUARANTORS_INSUFFICIENT`, `APPROVAL_MATRIX_NOT_ACTIVE` |
| pending_approval | approve | approved | `DECISION_TASK_MISMATCH`, `DECISION_ALREADY_STAGED`, `MFA_REQUIRED`, `SOD_VIOLATION`, `DFA_APPROVAL_LEVEL_EXCEEDED`, `TERMS_OUTSIDE_PRODUCT_RANGE` |
| pending_approval | refuse | refused | `DECISION_TASK_MISMATCH`, `DECISION_ALREADY_STAGED`, `MFA_REQUIRED`, `SOD_VIOLATION`, `REFUSAL_REASON_INVALID` |
| pending_approval, in_appraisal | return | draft | `COMMENT_REQUIRED`, `DECISION_TASK_MISMATCH`, `DECISION_ALREADY_STAGED`, `MFA_REQUIRED`, `SOD_VIOLATION` |
| approved | sign KFS | kfs_signed | `KFS_NOT_GENERATED`, `KFS_OUTDATED`, `APPROVAL_EXPIRED`, `DOCUMENT_ALREADY_SIGNED` |
| kfs_signed | sign agreement | contracted | `AGREEMENT_NOT_READY`, `GUARANTOR_DISCLOSURES_UNSIGNED`, `KFS_OUTDATED`, `APPROVAL_EXPIRED`, `DOCUMENT_ALREADY_SIGNED` |
| approved, kfs_signed | expire (scheduler) | expired | later commands answer `APPROVAL_EXPIRED` |
| contracted | release payout | payout_pending | `PAYOUT_NOT_CREATED`, `BENEFICIARY_NOT_VERIFIED`, `BENEFICIARY_NAME_MISMATCH`, `PAYOUT_NOT_APPROVED`, `APPROVAL_PENDING`, `POSTING_NOT_ALLOWED` |
| payout_pending | payout confirmed | disbursed | `PAYOUT_NOT_CASH`, `PAYOUT_STATUS_QUERY_IN_PROGRESS` (cash path) |
| approved … payout_pending | cancel | cancelled | `SETTLED_PAYOUT_EXISTS`, `APPROVAL_PENDING`, `COMMENT_REQUIRED` |
| draft, submitted | withdraw | withdrawn | `COMMENT_REQUIRED` |

Every command also answers `409 INVALID_TRANSITION` (with `current_status`) from any other status.

## Events this package publishes

| Event | Consumers | Key payload | Schema (CC-009) |
|---|---|---|---|
| customer.MemberRegistered | notifications, collections *(D-01, D-12)* | member id and no, type, display name, language, status, branch, centre, officer, channel, `origin` (`capture` / `import`: no welcome notice for `import`) | `events/MemberRegistered.json` |
| customer.MemberUpdated | collections *(D-12)* | member, member_version, change kind, changed non-sensitive fields and values; identity fields by name only, never NIDA or MSISDN | `events/MemberUpdated.json` |
| customer.MemberReady | collections, aml, audit, notifications *(+D-12)* | member, kyc ref (verification id, provider reference, provider_mode), valid consents | `events/MemberReady.json` |
| customer.GroupChanged | collections, loan-servicing *(D-12)* | full group snapshot: centre, branch, status, joint liability, schedule, open and ended memberships, group_version, change kind, `origin` (`capture` / `import`) | `events/GroupChanged.json` |
| customer.MemberDeceased | loan-servicing, collections, notifications *(D-10)* | member, date of death (= value_date), certificate document, `recorded_by` (maker), `approval_level`, `approvers[]` (user_id, approval_task_id, as LoanApproved) | `events/MemberDeceased.json` |
| customer.ProductVersionApproved | loan-servicing, finance, collections | full approved parameters incl. fees with GL account and VAT, late penalty with its cap (basis + `amount` Money / `rate` Rate, as fees), defaults applied with rule refs, sample EAR, effective_from | `events/ProductVersionApproved.json` |
| origination.ApplicationReceived | notifications *(D-01)* | application, type, member / group, product version, amount, channel, language | `events/ApplicationReceived.json` |
| origination.ApplicationRefused | notifications, compliance-reporting | reason code, notice due, notice-period rule; envelope `correlation_id` = notice correlation id (G2) | `events/ApplicationRefused.json` |
| origination.LoanApproved | payment-tracker, audit, notifications *(+D-01)* | approved terms, level, approvers, approval expiry and rule | `events/LoanApproved.json` |
| origination.PayoutConfirmed | loan-servicing, aml, notifications *(+D-02)* | ptx_id (= envelope correlation_id), terms, principal, deducted fees, payout amount, channel, beneficiary name and MSISDN / bank account (D-02), value date, evidence, provider_mode, collateral, guarantors | `events/PayoutConfirmed.json` |

All payloads are closed (`additionalProperties: false`); consumers still ignore unknown fields when a later minor adds one. Also published with the smss-chassis schemas: `exception.Raised` / `exception.Resolved` (D-04), `platform.UsageReported` (D-23), audit records (D-03).

## Events this package consumes

| Event | Producer | Key payload |
|---|---|---|
| loan.LoanClosed | loan-servicing | outcome; payload gains performance summary (max DPD, late-instalment count) |
| payments.AttemptStateChanged | payment-tracker | ptx, attempt, state |

## Synchronous dependencies (calls out)

- rule-engine `POST /evaluate`
- integration-hub ports IdentityVerification, CreditBureauEnquiry, AccountNameLookup
- aml (CDD screening + risk rating before a member becomes ready, FR-MEM-005 / FR-CMP-050)
- documents (KFS, agreement, guarantor disclosure, refusal letter rendering and signing)
- payment-tracker `POST /payments`, `GET /payments/{ptxId}` (inside the LoanPayout workflow)
- institution-iam (branch, centre, staff, lending-policy version, approval limits)
- smss-loan-math (quotes, KFS figures, EAR)


## Open items (CC-009)

- **Application decision path.** `:approve` / `:refuse` / `:return` stage the decision and its data against the open institution-iam task (`202 StagedDecision`); it takes effect only when the same user decides that task `approved` in institution-iam and `institution.TaskDecided` passes the re-check. `rejected` drops the staged decision and raises a new task; `returned` sends the application to draft. The DFA approval call path (dfa-mobile#17) and whether institution-iam should carry decision data instead are open.
- **Task types.** customer-origination raises tasks of types `customer-origination.<area>.<action>` (member.change, member.duplicate-resolution, member.blacklist, member.record-death, product.activate, approval-matrix.activate, application.approve, application.cancel, payout.release). institution-iam must accept them; it has no task close / cancel endpoint, so a superseded task is left open and its decision ignored. A change request to institution-iam is raised from a customer-origination service branch (a contract branch may not add CR rows owned by other packages).
- **Product activation approvers.** SPEC (FR-MEM-031) and SHARED-CORE §3.2 say maker plus one checker; ticket customer-origination#09 says two approvers, neither the maker. The contract supports one checker per task; the PO decides.
- **OTP phone verification (customer-origination#06).** `method: OTP` is reserved and refused with `PHONE_VERIFICATION_UNAVAILABLE` until an OTP send-and-check path is contracted (notifications or integration-hub Sms port; inbound reply not available, CC-008).
- **Bank / TIPS beneficiary check (customer-origination#23).** integration-hub AccountNameLookup supports MOBILE_WALLET only (CC-008), so bank and TIPS payouts show `not_supported_by_channel`; whether release is then allowed is a regulatory / PO decision.
- **Templates (customer-origination#20).** documents has template types KFS, AGREEMENT, GUARANTOR_DISCLOSURE, REFUSAL_LETTER; there is no PRICE_SCHEDULE (FR-MEM-033) or PAYOUT_RECEIPT type, and template ownership per lending policy is open. CR to documents raised from a service branch.
- **Cash payout (FR-ORG-056).** The till movement and teller drawer belong to payment-tracker / finance, which have no published endpoint yet; `:record-cash` stores the receipt and drawer reference and waits for that contract.
- **payment-tracker not published.** `POST /payments`, `GET /payments/{ptxId}`, `payments.AttemptStateChanged` / `PaymentSettled` payloads are taken from CONTRACTS-INDEX only; what payment-tracker does on `origination.LoanApproved` is open (payment-tracker#03). Consuming `payments.PaymentReversed` for the cancellation of a reversed payout needs customer-origination added as its consumer.
- **aml not published.** `POST /aml/screenings`, risk and `eligibility-flag` are taken from CONTRACTS-INDEX; screening outcome codes are held by aml and shown only as neutral states.
- **notifications G2.** Delivery events that stop / escalate the refusal-notice clock (`notifications.NoticeDelivered` / `NoticeUndelivered`, proposal G2) are not published by notifications, so `POST /events` does not list them as consumed in this version and the clock stops only on `refusal-notice:mark-handed-over`. A change request to notifications is raised from a customer-origination service branch; consuming them later is an additive change.
- **Payout release approval (contract interpretation, developer / PO to confirm).** §16.1 guards `contracted → payout_pending` with "Payout approved; beneficiary verified". The contract reads this as: `POST …/payout:release` itself raises the `payout.release` institution-iam task (202, `release.status = pending_approval`) unless the amount is below the rule-engine auto-release limit; a repeat `:release` while the task is open answers `409 APPROVAL_PENDING`; an `approved` TaskDecided re-checks the beneficiary guard and moves the application to `payout_pending` with no further call; a `rejected` TaskDecided sets `release.status = rejected`, and every later `:release` answers `422 PAYOUT_NOT_APPROVED` until `PATCH …/payout` resets the release (and the beneficiary check), after which `:release` raises a new task.
- **loan-servicing fields.** Which `PayoutConfirmed` field identifies a refinanced loan (loan-servicing#19) and the insurance premium and cover figures for the KFS / EAR (loan-servicing#21, OI-15) are open; both would be additive.
- **Charge clauses (collections#19)** and **tipping-off flags (web-workspace#18)** in the agreement and screens: no customer-origination field added until decided.
- **NIDA path for the DFA (dfa-mobile#15).** Biometric capture goes through `POST /members/{id}/kyc/nida-verify` forwarded by collections dfa-sync; offline handling is open.
- **G8 list endpoints.** No screen map exists in web-workspace#01 yet. The list / search endpoints were derived from web-workspace#05–#08; further list endpoints and filters can follow as additive changes when the map is published.
- **Imports (D-18).** Imported members start in `draft` [Default] and go through the normal readiness checks; whether a legacy KYC result may be carried over is a PO decision. Committed imports emit `customer.MemberRegistered` / `customer.GroupChanged` with `origin = import`; notifications must not send welcome notices for them.
- **[Default] values.** Exception types (`ORIGINATION_TASK_DECISION_REJECTED`, `PAYOUT_EVIDENCE_DISAGREEMENT`, owner role finance lead), usage meters (`members.registered`, `applications.created`, `kyc.nida_verifications`, `crb.enquiries`, tariff profile = hub provider profile) and the idempotency retention of 7 days are [Default] names to confirm.
- **Contract test.** Schemas and validated examples are published; the executable JUnit contract test lands in customer-origination#02.

## Contract additions from DECISIONS.md (binding)

### APIs you now also provide

| Method and path | Purpose | Called by | Decision |
|---|---|---|---|
| POST /members/{id}:record-death | Record a death with certificate (maker-checker) | web-workspace | D-10 |
| POST /imports/{entity}?mode=dry-run|commit | Bulk import of members, groups, memberships, guarantors | migration-service | D-18 |

### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| customer.MemberRegistered | notifications, collections | member, language, branch, officer | D-01, D-12 |
| customer.MemberUpdated | collections | member, changed fields (non-sensitive), version | D-12 |
| customer.GroupChanged | collections, loan-servicing | group, centre, memberships, joint liability | D-12 |
| customer.MemberDeceased | loan-servicing, collections, notifications | member, date of death, certificate doc ref | D-10 |
| origination.ApplicationReceived | notifications | application, member, channel | D-01 |
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| collections.AttendanceSummarised | collections | member, month, meetings held, attended | D-21 |
| compliance.ComplaintOpened | compliance-reporting | complaint, member, loan, disputed amount | D-07, D-21 |
| compliance.ComplaintResolved | compliance-reporting | complaint, outcome | D-07, D-21 |
| payments.PaymentSettled | payment-tracker | ptx_id, purpose, amount, evidence source, value date | D-08 |
| institution.CentreChanged | institution-iam | centre, branch, officer, meeting schedule | D-12 |
| institution.PortfolioTransferred | institution-iam | transfer id, centres, from/to officer and branch, effective date | D-22 |
| institution.TaskDecided | institution-iam | task, business key, decision, approver, comment | D-24 |
| loan.LoanActivated | loan-servicing | existing payload | D-12 |
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Additional synchronous calls

- aml `POST /aml/screenings`, `GET /aml/members/{id}/eligibility-flag` (D-02, D-21)
- institution-iam `POST /tasks` (approvals, D-24) and `POST /portfolio-transfers/{id}:ack` (D-22)

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/customer-origination/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
