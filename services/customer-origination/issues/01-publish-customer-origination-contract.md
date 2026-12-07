# 01: Publish the customer-origination contract

**Requirements:** None (contract-first gate for all FR-MEM / FR-ORG tickets; D-01, D-02, D-09, D-10, D-12, D-18)

**What to build:** Consumers (web-workspace, dfa-mobile via collections, loan-servicing, finance, collections, aml, notifications, payment-tracker, compliance-reporting, migration-service, audit) can code against a merged, linted contract for customer-origination before any implementation exists. The full OpenAPI 3.1 for every provided endpoint, one JSON Schema per published event in the shared envelope, and the reporting view column list are published through a contract-change branch flow with a ledger entry per consumer.

**Blocked by:** None (can start immediately)

**Status:** done

- [x] OpenAPI 3.1 published for the base path `/api/customer-origination/v1` covering every key endpoint in CONTRACTS.md (members, NIDA verify, consents, groups, group members, products, product versions, applications and the :submit / :recommend / :approve / :refuse commands, CRB enquiries, KFS / agreement generate and document sign, payout:release) plus the endpoints derived from SPEC.md (withdraw, return, start appraisal, cancel, expire visibility, guarantors, application documents, appraisal record, product activation, approval matrix, price schedule, eligibility result, education sessions, member changes)
  - `contracts/openapi.yaml` (CC-009): 115 operations under `/api/customer-origination/v1`; key endpoints plus `:withdraw`, `:return`, `:start-appraisal`, `:cancel`, expiry visible as status `expired` and `approval_expires_on`, `/guarantors`, application `/documents`, `/appraisal`, product version `:submit` (activation), `/approval-matrices`, `/price-publications`, `/eligibility-checks`, `/education-sessions`, `/members/{id}/changes`.
- [x] Decision-added endpoints included: record death with certificate (D-10) and bulk import of members, groups, memberships and guarantors with dry-run and commit modes (D-18)
  - `POST /members/{memberId}:record-death` (maker-checker, certificate document) and `POST /imports/{entity}?mode=dry-run|commit` for members, groups, memberships, guarantors, with `GET /imports/{entity}/{importId}`.
- [x] Every state-changing POST/PATCH declares a required Idempotency-Key header; every error response is RFC 9457 problem+json with a documented stable code per failure (e.g. guard failures of each §16.1 transition)
  - `IdempotencyKey` parameter required on every state-changing POST / PATCH (not on `POST /events` and the two read-only POSTs); problem+json catalogue `components.x-problem-codes`, one code per §16.1 guard failure mapped in `components.x-transition-guards`.
- [x] Event JSON Schemas in the §18.3 envelope for customer.MemberRegistered, MemberUpdated, MemberReady, GroupChanged, MemberDeceased, ProductVersionApproved, origination.ApplicationReceived, ApplicationRefused, LoanApproved, PayoutConfirmed (payload includes beneficiary name and MSISDN/account per D-02)
  - `contracts/events/*.json` (ten schemas, `allOf` the chassis envelope) with `events/examples/*.example.json`, each validated against its schema (plus negative checks); PayoutConfirmed carries `beneficiary.name` and `msisdn` / `bank_account`. Schema + validated example published; JUnit contract test lands in customer-origination#02.
- [x] MemberUpdated schema carries only non-sensitive changed fields (no NIDA number or phone in clear)
  - `changes` admits only non-sensitive fields (closed object); identity fields appear by name only in `sensitive_fields_changed`; a NIDA number or MSISDN in `changes` fails validation.
- [x] Reporting view published with a stable column list for members, groups, products/versions, applications, decisions and payouts (D-09)
  - `contracts/reporting-view.yaml`, view_version 1: member, member_consent, customer_group, group_membership, education_session, product, product_version, fee_definition, price_publication, application, appraisal, crb_enquiry, decision, refusal_notice, guarantor, collateral_item, payout, repeat_eligibility; no personal identifiers, contact data, GPS, free text or AML data.
- [x] Contract change raised in a contract-change branch with one PENDING ledger line per consumer named in CONTRACTS.md and CONTRACTS-INDEX.md updated
  - Branch `contracts/customer-origination/CC-009-publish-customer-origination`; CONTRACT-CHANGES.md CC-009 with 14 PENDING lines (aml, audit, cdc-relay, collections, compliance-reporting, dfa-mobile, finance, institution-iam, loan-servicing, migration-service, notifications, payment-tracker, qa-e2e, web-workspace); CONTRACTS-INDEX.md Published line, New APIs rows and event schema references.
- [x] OpenAPI lint passes in the build
  - `./gradlew check` (lintContracts: OpenAPI 3.1 + JSON Schema) green; Redocly recommended lint valid.
- [x] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
  - Ticked on the contract as published, with a caveat: no screen map exists in web-workspace#01 yet. The G8 list / search endpoints (`?limit&cursor`) were derived from web-workspace#05–#08 instead; further list endpoints and filters can follow as additive changes when the map is published (open item in CONTRACTS.md).
