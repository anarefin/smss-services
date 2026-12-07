# Contract change ledger

The single record of every **published** contract change and of which consuming services have adopted it. Every agent session reads this file at start (see `developer-guide.md` §5–6). "Service" here means any unit in the root `CLAUDE.md` table, including the libraries, `deploy/`, the apps and `tests/e2e`.

- Asking for a change is a different thing: a consumer that needs something new adds a row to `contracts/CHANGE-REQUESTS.md`. The owner turns that request into a CC here.
- `contracts/CONTRACTS-INDEX.md` and `<pkg-dir>/contracts/` always show the **current** contract. This file shows **what changed, when, and who still has to adopt it**.

## Rules

1. **What counts as a contract change:** any change to an OpenAPI path, method, request/response field, status or error code; any event name, schema field or semantics; any reporting view; any change to an idempotency, tenancy or auth header contract.
2. **ID:** `CC-NNN`, the next free number on `main`. If two contract branches take the same number, the one merged second renumbers when it rebases.
3. **Who edits what:**
   - The **owner** service adds the summary row and the `### CC-NNN` section, in a contract branch `contracts/<owner>/CC-NNN-short-name` that merges to `main` before any code that depends on it.
   - A **consumer** service changes **only its own checklist line** (`- [ ] <service>: …`) in its own service branch. It never edits another line, the summary row or the description.
   - The owner (or you, as orchestrator) sets the summary `Status` to `ADOPTED` once every consumer line is `DONE` or `N/A`.
   - A contract branch may add its own section and summary row, and change only summary rows it owns. Every other existing line is append-only for it. `scripts/check-scope.sh` and the `.githooks/pre-push` hook enforce this.
4. **Compatibility:**
   - The default is `ADDITIVE`: new optional fields or new endpoints/events. Consumers must ignore unknown fields.
   - `BREAKING` means a removed or renamed field, a changed type or meaning, or a removed endpoint. It needs a new version (a `/v2/...` path or an event `schemaVersion` bump). The owner serves old and new versions side by side until every consumer is `DONE`. Removing the old version is a separate `DEPRECATION` CC.
   - If the change alters a decision, add a `DECISIONS.md` entry in the same MR. `DECISIONS.md` wins.
5. **Append-only:** never delete or rewrite a past CC section. Correct a mistake with a new CC that references the old one.

**CC status:** `PROPOSED` (branch open, not merged) → `PUBLISHED` (merged to `main`, consumers pending) → `ADOPTED` (all consumers `DONE`/`N/A`) → `CLOSED` (for a deprecation: old version removed).

**Consumer status:** `PENDING` → `IN-PROGRESS` → `DONE`, or `N/A` (with a reason).

## Summary

| CC | Date | Owner | Contract (API / event + file) | Kind | Version | Source (CR #, D-xx, req ID) | Status |
|---|---|---|---|---|---|---|---|
| CC-000 | 2026-12-05 | loan-servicing | `loan.RepaymentAllocated` — `services/loan-servicing/contracts/events/RepaymentAllocated.json` | ADDITIVE | 1.0 → 1.1 | EXAMPLE | EXAMPLE |
| CC-001 | 2026-12-05 | smss-chassis | smss-chassis public API 0.1.0 (`libs/smss-chassis/contracts/public-api.md`, `public-api.txt`) + §18.3 envelope, `exception.Raised`, `exception.Resolved`, `platform.UsageReported` — `libs/smss-chassis/contracts/events/*.json` | ADDITIVE | — → 0.1.0 / schemas v1 | smss-chassis#01, D-16, D-30, D-04, D-23 | PROPOSED |
| CC-002 | 2026-12-05 | smss-loan-math | smss-loan-math public API 0.1.0 (`libs/smss-loan-math/contracts/public-api.md`, `public-api.txt`) + golden-vector bundle `libs/smss-loan-math/contracts/golden-vectors.json` and schema `golden-vectors.schema.json` | ADDITIVE | — → 0.1.0 / bundle 0.1.0 | smss-loan-math#01, §15, D-17, D-32 | PROPOSED |
| CC-003 | 2026-12-06 | institution-iam | institution-iam API v1 (`services/institution-iam/contracts/openapi.yaml`) + events `institution.BranchDayOpened`, `BranchDayClosed`, `BranchDayProvisionallyClosed`, `DeviceEnrolled`, `DeviceBlocked`, `CentreChanged`, `PortfolioTransferred`, `TaskDecided`, `MfiStatusChanged`, `TenantPlacementChanged` — `services/institution-iam/contracts/events/*.json` + `reporting-view.yaml` | ADDITIVE | — → API 1.0.0 / schemas v1 / view 1 | institution-iam#01, CR #1, CR #12, D-09, D-11, D-12, D-18, D-20, D-22, D-23, D-24, G1, G3, G8 | PROPOSED |
| CC-004 | 2026-12-06 | audit | audit API v1 (`services/audit/contracts/openapi.yaml`) + audit record schema `audit.RecordWritten` — `services/audit/contracts/events/AuditRecord.json` + `reporting-view.yaml` | ADDITIVE | — → API 1.0.0 / schema v1 / view 1 | audit#01, D-03, D-04, D-09, D-14, D-23, G8 | PROPOSED |
| CC-005 | 2026-12-07 | provider-sim | provider-sim control API v1 (`services/provider-sim/contracts/openapi.yaml`, SRS §19.5 `/sim/v1/X` = `/api/provider-sim/v1/X`) + provider surfaces `providers/*.yaml` + callbacks `callbacks/*.json` + interim formats `formats/` (bot-returns, crb-monthly-file, str-goaml 1.0.0) + `reporting-view.yaml` | ADDITIVE | — → API 1.0.0 / provider surfaces 1.0.0 / callback schemas v1 / formats 1.0.0 / view 1 | provider-sim#01, SIM-001–011, CR #6 (provider-sim part), D-03, D-04, D-09, D-14, D-19, D-23, OI-04, OI-12, OI-14, OI-25 | PROPOSED |
| CC-006 | 2026-12-07 | documents | documents API v1 (`services/documents/contracts/openapi.yaml`) + event `documents.TemplatePublished` — `services/documents/contracts/events/TemplatePublished.json` (example `events/examples/TemplatePublished.example.json`) + `reporting-view.yaml` | ADDITIVE | — → API 1.0.0 / schema v1 / view 1 | documents#01, FR-SHR-060–062, NFR-RET-001, D-03, D-04, D-09, D-12, D-23, D-24, OI-06, G8 | PROPOSED |
| CC-007 | 2026-12-07 | rule-engine | rule-engine API v1 (`services/rule-engine/contracts/openapi.yaml`) + event `rule.RuleVersionApproved` — `services/rule-engine/contracts/events/RuleVersionApproved.json` (example `events/examples/RuleVersionApproved.example.json`) + `reporting-view.yaml` | ADDITIVE | — → API 1.0.0 / schema v1 / view 1 | rule-engine#01, FR-SHR-010–014, NFR-PERF-002, D-03, D-04, D-09, D-12, D-23, D-24, OI-01, OI-02, G1, G8 | PROPOSED |

## Changes

<!-- Append new sections at the end. Copy the CC-000 template. Keep one checklist line per consumer service, in the format "- [ ] <service>: STATUS — <branch or commit> — <note>". -->

### CC-000 — EXAMPLE: add `penaltyPortion` to `loan.RepaymentAllocated`

> **This is a format example, not a real change.** Copy it for new entries; do not adopt it.

- **Owner:** loan-servicing
- **Contract file(s):** `services/loan-servicing/contracts/events/RepaymentAllocated.json`
- **Kind / version:** ADDITIVE, schema 1.0 → 1.1
- **Source:** CR #— / req FR-LSV-0xx
- **Contract MR:** `contracts/loan-servicing/CC-000-penalty-portion` (!—)
- **What changed:** new optional field `penaltyPortion` (Money, NUMERIC(18,2) as string) in the allocation split. Existing fields unchanged.
- **What consumers must do:** read `penaltyPortion` when present and treat it as 0 when absent (for example, finance posts it to the penalty income GL line).
- In a real entry, each `<consumer-service-x>` is a name from the root `CLAUDE.md` table, e.g. `finance`.
- **Old version removal (BREAKING only):** n/a

**Consumer adoption**

- [ ] <consumer-service-a>: PENDING — — —
- [ ] <consumer-service-b>: IN-PROGRESS — finance/FR-FIN-020-penalty-gl — —
- [x] <consumer-service-c>: DONE — a1b2c3d — —
- [x] <consumer-service-d>: N/A — — does not use the split

### CC-001 — Publish smss-chassis 0.1.0 public API and the envelope, exception and usage event schemas

- **Owner:** smss-chassis
- **Contract file(s):** `libs/smss-chassis/contracts/public-api.md`, `libs/smss-chassis/contracts/public-api.txt`, `libs/smss-chassis/contracts/events/EventEnvelope.json`, `events/ExceptionRaised.json`, `events/ExceptionResolved.json`, `events/UsageReported.json`
- **Kind / version:** ADDITIVE (first publication), artifact `com.smss:smss-chassis:0.1.0`, event schemas version 1
- **Source:** smss-chassis#01 / D-16, D-30, D-04, D-23
- **Contract MR:** `contracts/smss-chassis/CC-001-publish-smss-chassis` (!—)
- **What changed:** first chassis artifact with the full public API surface (tenant context, outbox, inbox, idempotency, problem+json, Money, clock, field encryption, masking, event envelope, audit outbox, exception events, usage reporting, service-to-service auth), each type marked STABLE, INCUBATING or UNIMPLEMENTED (UNIMPLEMENTED entry points throw `NotYetImplementedException` naming the delivering ticket). JSON Schemas for the §18.3 envelope with the SRS field names unchanged, `exception.Raised` / `exception.Resolved` (severity critical/financial/operational, SLA as ISO-8601 duration) and `platform.UsageReported` (meter, quantity, date, tariff_profile). Registry layout and lint described in `contracts/CONTRACTS-INDEX.md`.
- **What consumers must do:** pin `smss-chassis = "0.1.0"` in `services/<name>/gradle/smss.versions.toml` (by coordinates, never `project(...)`) and code against the listed entry points; use `X.unimplemented()` placeholders until the delivering version ships. Event producers/consumers validate envelopes against `EventEnvelope.json`; exceptions-recon consumes the exception schemas, institution-iam the usage schema. Mark `N/A` if the service does not use the chassis.
- **Old version removal (BREAKING only):** n/a

**Consumer adoption**

- [ ] aml: PENDING — — —
- [ ] audit: PENDING — — —
- [ ] cdc-relay: PENDING — — —
- [ ] collections: PENDING — — —
- [ ] compliance-reporting: PENDING — — —
- [ ] customer-origination: PENDING — — —
- [ ] documents: PENDING — — —
- [ ] exceptions-recon: PENDING — — —
- [ ] finance: PENDING — — —
- [ ] institution-iam: PENDING — — —
- [ ] integration-hub: PENDING — — —
- [ ] loan-servicing: PENDING — — —
- [ ] migration-service: PENDING — — —
- [ ] notifications: PENDING — — —
- [ ] payment-tracker: PENDING — — —
- [ ] provider-sim: PENDING — — —
- [ ] rule-engine: PENDING — — —
- [ ] sector-reports: PENDING — — —
- [ ] web-workspace: PENDING — — —

### CC-002 — Publish smss-loan-math 0.1.0 public API, conventions and golden-vector bundle

- **Owner:** smss-loan-math
- **Contract file(s):** `libs/smss-loan-math/contracts/public-api.md`, `libs/smss-loan-math/contracts/public-api.txt`, `libs/smss-loan-math/contracts/golden-vectors.json`, `libs/smss-loan-math/contracts/golden-vectors.schema.json`
- **Kind / version:** ADDITIVE (first publication), artifact `com.smss:smss-loan-math:0.1.0`, with the bundle as `com.smss:smss-loan-math:0.1.0:golden-vectors@json` and its schema as `:golden-vectors-schema@json`
- **Source:** smss-loan-math#01 / §15 preamble, D-17, D-32
- **Contract MR:** `contracts/smss-loan-math/CC-002-publish-smss-loan-math` (!—)
- **What changed:** first loan-math artifact. One entry point per §15 capability (`ScheduleGenerator` 15.1, `DailyAccrual` 15.2, `BackDatedRecalculation` 15.3, `DaysPastDue` 15.4, `PortfolioQuality` 15.5, `EffectiveAnnualRate` 15.6, `PayoffQuote` 15.7, `CapitalAndLiquidity` 15.8) with request/result records in domain terms, all UNIMPLEMENTED (calls throw `NotYetImplementedException` naming the delivering ticket). STABLE conventions: `Amount` (exact NUMERIC(18,2), posted amounts half-up to whole shillings), `AnnualRate` (NUMERIC(9,6) annual decimal), `RuleValue` (every regulatory/[Default] value is a caller input with rule key + version; results echo them in `parametersUsed()`), `LoanMathInputException` stable codes. Golden-vector bundle format (JSON Schema 2020-12) with TV-SCH-01 and TV-EAR-01, versioned with the library. Compatibility rules in `libs/smss-loan-math/CHANGELOG.md`.
- **What consumers must do:** pin `smss-loan-math = "0.1.0"` in `services/<name>/gradle/smss.versions.toml` and declare it by coordinates (never `project(...)`); code against the entry points, passing rule-engine values as `RuleValue` and storing `parametersUsed()` + `LoanMathInfo.version()` on each decision; upgrade to the MINOR that implements a capability before calling it. dfa-mobile downloads `com.smss:smss-loan-math:<version>:golden-vectors@json` and runs every vector in its Kotlin port. Mark `N/A` if the service does no §15 calculation.
- **Old version removal (BREAKING only):** n/a

**Consumer adoption**

- [ ] collections: PENDING — — —
- [ ] compliance-reporting: PENDING — — —
- [ ] customer-origination: PENDING — — —
- [ ] dfa-mobile: PENDING — — —
- [ ] finance: PENDING — — —
- [ ] loan-servicing: PENDING — — —
- [ ] migration-service: PENDING — — —

### CC-003 — Publish the institution-iam contract (OpenAPI, events, reporting view)

- **Owner:** institution-iam
- **Contract file(s):** `services/institution-iam/contracts/openapi.yaml`, `services/institution-iam/contracts/events/BranchDayOpened.json`, `events/BranchDayClosed.json`, `events/BranchDayProvisionallyClosed.json`, `events/DeviceEnrolled.json`, `events/DeviceBlocked.json`, `events/CentreChanged.json`, `events/PortfolioTransferred.json`, `events/TaskDecided.json`, `events/MfiStatusChanged.json`, `events/TenantPlacementChanged.json`, `services/institution-iam/contracts/reporting-view.yaml`
- **Kind / version:** ADDITIVE (first publication), API `/api/institution-iam/v1` 1.0.0, event schemas version 1, reporting view version 1
- **Source:** institution-iam#01 / CR #1, CR #12 / D-09, D-11, D-12, D-18, D-20, D-22, D-23, D-24 / proposals G1, G3, G8
- **Contract MR:** `contracts/institution-iam/CC-003-publish-institution-iam` (!—)
- **What changed:** first institution-iam contract. OpenAPI 3.1 for the §18.2 branch-day endpoints (open, close, provisional-close) plus reopen; the decision endpoints (bulk imports with dry-run/commit, D-18; device enrolment codes, register, block, D-11; approval tasks create, inbox, decide, D-24; portfolio transfer start and ack, D-22); and the endpoints derived from SPEC.md: MFI register import and search, admission, tenant directory (status, posting_allowed and per-service placement per mfi_id, list of placements with `min_level`, placement history), onboarding stage progress and opening-balance certificate, suspension / take-over / exit / tenancy move, reference data, holiday calendar, working-day check and due-date roll, MFI profile, regions / branches / centres, staff, governance and lending-policy registers, BoT submissions, access review, usage statements and pricing, with cursor-paginated list/search endpoints. Every POST/PATCH requires `Idempotency-Key`; errors are RFC 9457 problem+json with stable codes (catalogue `components.x-problem-codes`, including FINANCIAL_EXCEPTION_OPEN, MFI_SUSPENDED, MFI_READ_ONLY, POSTING_NOT_ALLOWED); money is a decimal string; `mfi_id` is a read-only platform-issued UUIDv7. Ten event schemas in the §18.3 envelope, including `institution.MfiStatusChanged` (G3) and `institution.TenantPlacementChanged` (CR #1). Reporting view with the stable column list of the `institution_iam` tables (D-09). No reopen event is published (open item in `services/institution-iam/CONTRACTS.md`). Approval tasks: `maker` comes from the authenticated token (for service callers, the on-behalf-of user claim, trusted service clients only), `required_permission` and approval limits from a server-side registry keyed by (source_service, type), and `deep_link` must be a relative path. Tenant scope: on `/mfis/{mfiId}…` and `mfi_id`-filtered operations open to MFI roles, the mfiId must equal the token `mfi_id` unless the caller is sse-operator, else `404 MFI_SCOPE_MISMATCH`. `institution.BranchDayOpened` carries the open exceptions carried into the new day (`carried_exceptions`).
- **Proposals, not decisions:** G1 (platform-wide tables without `mfi_id`: holiday calendar, MFI register), G3 (the `OperatingStatus` mapping and `posting_allowed`) and G8 (list/search endpoints for web-workspace screens) are proposals in `.scratch/DECISIONS-PROPOSED.md`. They need DECISIONS.md entries by the architecture owner; this contract branch cannot edit DECISIONS.md. A decision that differs changes this contract by a later CC.
- **What consumers must do:** code and stub against the published files. smss-chassis binds `TenantDirectory` to `GET /tenant-directory/{mfiId}` and `placements()` to `GET /tenant-directory?min_level=2`, invalidates on `institution.TenantPlacementChanged`, and feeds the MFI status guard (smss-chassis#17) from `institution.MfiStatusChanged`. finance and collections consume the branch-day events; collections the device, centre and transfer events; customer-origination, loan-servicing and collections apply `PortfolioTransferred` and call `:ack`; services that raise approvals call `POST /tasks` and consume `TaskDecided`; migration-service promotes through `POST /imports/{entity}`; web-workspace and dfa-mobile use the screen and device endpoints; compliance-reporting and cdc-relay read only the columns in `reporting-view.yaml`; cdc-relay also keeps one replication slot per database from `GET /tenant-directory?min_level=` and `institution.TenantPlacementChanged` (cdc-relay#05). Every service may use reference data and the calendar. Mark `N/A` with a reason if unused.
- **Old version removal (BREAKING only):** n/a

**Consumer adoption**

- [ ] aml: PENDING — — —
- [ ] audit: PENDING — — —
- [ ] cdc-relay: PENDING — — —
- [ ] collections: PENDING — — —
- [ ] compliance-reporting: PENDING — — —
- [ ] customer-origination: PENDING — — —
- [ ] dfa-mobile: PENDING — — —
- [ ] documents: PENDING — — —
- [ ] exceptions-recon: PENDING — — —
- [ ] finance: PENDING — — —
- [ ] integration-hub: PENDING — — —
- [ ] loan-servicing: PENDING — — —
- [ ] migration-service: PENDING — — —
- [ ] notifications: PENDING — — —
- [ ] payment-tracker: PENDING — — —
- [ ] provider-sim: PENDING — — —
- [ ] rule-engine: PENDING — — —
- [ ] sector-reports: PENDING — — —
- [ ] smss-chassis: PENDING — — —
- [ ] web-workspace: PENDING — — —

### CC-004 — Publish the audit contract (OpenAPI, audit record schema, reporting view)

- **Owner:** audit
- **Contract file(s):** `services/audit/contracts/openapi.yaml`, `services/audit/contracts/events/AuditRecord.json`, `services/audit/contracts/reporting-view.yaml`
- **Kind / version:** ADDITIVE (first publication), API `/api/audit/v1` 1.0.0, audit record schema version 1 (`event_type` `audit.RecordWritten`, `event_version` 1), reporting view version 1
- **Source:** audit#01 / D-03, D-04, D-09, D-14, D-23 / proposal G8
- **Contract MR:** `contracts/audit/CC-004-publish-audit` (!—)
- **What changed:** first audit contract. The audit record JSON Schema (single source of the `AuditAction`, `VisibilityClass`, `ActorType`, `Scope` and `Actor` definitions in `$defs`, which the OpenAPI file `$ref`s; §18.3 envelope, payload: `record_id` = envelope `event_id`, `mfi_id` = envelope `mfi_id`, `scope` TENANT/PLATFORM, `source_service`, `occurred_at`, `action` in the FR-SHR-070 vocabulary LOGIN, LOGIN_FAILED, SENSITIVE_VIEW, CREATE, UPDATE, APPROVAL, REJECTION, EXPORT, CONFIGURATION_CHANGE, SUPPORT_ACCESS, DFA_SYNC, optional `action_detail`, structured `actor`, `entity_type` / `entity_id`, `before` / `after` of changed fields only (masked by the chassis), `ip_address`, `device_id`, `user_agent`, `visibility_class` STANDARD/AML_RESTRICTED, optional `context`). OpenAPI 3.1: `POST /audit-records`, relay-only (client `cdc-relay`), required `Idempotency-Key` equal to `record_id` (422 IDEMPOTENCY_KEY_MISMATCH otherwise), idempotent by `record_id`, unique across all tenants (same content as received, compared before audit forces `AML_RESTRICTED` on aml records → 200 replay; other content, or the same `record_id` under another `mfi_id` → 409 AUDIT_RECORD_CONFLICT, never a second row), tenant from the record's `mfi_id`, which must equal the envelope's (422 AUDIT_MFI_MISMATCH); cursor-paginated search `GET /audit-records` with required date range and explicit filters, and `GET /audit-records/{id}` with chain position; export as `POST /exports` with `Idempotency-Key` (format CSV or JSONL, async job with root-hash manifest, file stored through documents; CSV cells starting with `=`, `+`, `-`, `@`, tab or CR are prefixed with a single quote in every free-text column, JSON-string columns included) plus `GET /exports`, `GET /exports/{id}`; daily root-hash reads and verification per MFI and day (`GET /root-hashes`, `GET /root-hashes/{date}` with root hash, previous root hash, record count, WORM object reference and latest result; `POST`/`GET /root-hashes/{date}/verifications`, `Verification.result` a named `VerificationResult` enum); `POST /events` (smss-chassis inbox). Search, export and root-hash reads are for internal-auditor, bot-examiner and external-auditor of the token's MFI (403 AUDIT_ROLE_REQUIRED otherwise); starting a verification is internal-auditor only (plus audit's in-process scheduler); sse-operator reads platform-tenant records only (a proposal beyond audit#05, needs sign-off). Role-based visibility [Default], configurable: bot-examiner (and, pending confirmation, external-auditor) do not see AML_RESTRICTED records (tipping-off), and for those roles audit also leaves out `seq`, `previous_record_hash` and `record_hash` (record views and exports), `record_count` (`DailyRoot`) and `records_checked` and `first_broken_seq` (`Verification`), and, since the published chain algorithm would let them detect hidden records from a mismatching root, every chain commitment: `root_hash`, `previous_root_hash` and the `worm` reference (`DailyRoot`), `root_hash`, `previous_root_hash` and `worm_object_key` (export manifest days) and `computed_root_hash` and `stored_root_hash` (`Verification`); they see only each day, its sealed status and the verification status and result, verified over the full chain on the server (reporting-view consumers must drop the same columns for those roles). `AuditRecordView` is an `allOf` of the record payload and the chain fields. Hash-chain algorithm `SMSS-AUDIT-CHAIN-1` (EAT day of append, gapless seq, SHA-256 over RFC 8785 canonical JSON, day root to MinIO WORM) is in `info.description`. Problem-code catalogue `components.x-problem-codes`. Reporting view: `audit_record` keyed by `record_id` (without before/after, context, IP, device, user agent), `audit_daily_root`, `audit_export` (D-09). audit publishes no event of its own.
- **Differences from smss-chassis `AuditEntry` (0.x, INCUBATING):** the chassis record has `action`, `entityType`, `entityId`, `before`, `after`, `ipOrDevice` and the writer adds actor, mfi_id and timestamp. This schema also needs `record_id`, `scope`, `source_service`, `action_detail`, `ip_address` and `device_id` as two fields instead of `ipOrDevice`, `user_agent`, `visibility_class`, `context` and the structured `actor` (type, user_id, username, roles, client_id, on_behalf_of, support_access_grant_id).
- **Open items** (details in `services/audit/CONTRACTS.md`): export file storage through documents (documents#01 not published, so only `document_id` is defined); platform-tenant convention for records without an MFI (`audit.platform-mfi-id`); relay tenant taken from the record (audit#03); external-auditor and internal-auditor visibility defaults; examiners and external auditors cannot verify integrity independently at all, only through audit's verification result, which conflicts with audit#05 (a per-visibility-class chain or a Merkle root over the visible classes is the later-CC option, needs a decision); the empty-day root signal is closed for those roles since they no longer see roots; sse-operator platform access needs sign-off; screen map (G8) not yet published by web-workspace#01. G8 is a proposal in `.scratch/DECISIONS-PROPOSED.md`, not a decision.
- **What consumers must do:** code and stub against the published files. smss-chassis extends `AuditEntry` / `AuditWriter` (smss-chassis#09) so each audit_outbox row validates against `events/AuditRecord.json`, with actor, IP, device and user agent from the request context and `visibility_class` settable by the caller (default STANDARD). cdc-relay delivers each audit_outbox row to `POST /audit-records` with its client-credentials token and `Idempotency-Key` = `record_id`, treats 200/201 as delivered and retries / dead-letters anything else (cdc-relay#07). institution-iam writes LOGIN / LOGIN_FAILED records from the Keycloak event listener in this schema (`source_service` institution-iam) and never issues the platform tenant id. aml marks its case, alert, screening-review and STR records `AML_RESTRICTED`. collections writes DFA_SYNC records for accepted device syncs. web-workspace writes SENSITIVE_VIEW and EXPORT records (AML screens as `AML_RESTRICTED`) and builds the audit search, export and integrity screens (web-workspace#19) on the search, export and root-hash endpoints. compliance-reporting reads only the columns in `reporting-view.yaml`. Mark `N/A` with a reason if unused.
- **Old version removal (BREAKING only):** n/a

**Consumer adoption**

- [ ] aml: PENDING — — —
- [ ] cdc-relay: PENDING — — —
- [ ] collections: PENDING — — —
- [ ] compliance-reporting: PENDING — — —
- [ ] institution-iam: PENDING — — —
- [ ] smss-chassis: PENDING — — —
- [ ] web-workspace: PENDING — — —

### CC-005 — Publish the provider-sim contract (control API, provider surfaces, callbacks, interim formats, reporting view)

- **Owner:** provider-sim
- **Contract file(s):** `services/provider-sim/contracts/openapi.yaml`, `services/provider-sim/contracts/common.yaml`, `services/provider-sim/contracts/providers/nida.yaml`, `providers/crb.yaml`, `providers/mm.yaml`, `providers/bank.yaml`, `providers/sms.yaml`, `providers/email.yaml`, `providers/bot.yaml`, `providers/fiu.yaml`, `providers/ins.yaml`, `providers/lists.yaml`, `services/provider-sim/contracts/callbacks/*.json` (16 schemas) and `callbacks/README.md`, `services/provider-sim/contracts/formats/README.md`, `formats/bot-returns/1.0.0/bot-return.schema.json`, `formats/crb-monthly-file/1.0.0/crb-monthly-file.schema.json`, `crb-acceptance-file.schema.json`, `crb-rejection-file.schema.json`, `formats/str-goaml/1.0.0/str.xsd` (each with an example), `services/provider-sim/contracts/reporting-view.yaml`
- **Kind / version:** ADDITIVE (first publication), control API `/api/provider-sim/v1` 1.0.0, provider surfaces 1.0.0, callback schemas version 1, interim formats 1.0.0, reporting view version 1
- **Source:** provider-sim#01 / SIM-001 to SIM-011, §19.3 to §19.5 / CR #6 (provider-sim part) / D-03, D-04, D-09, D-14, D-19, D-23 / OI-04, OI-12, OI-14, OI-25
- **Contract MR:** `contracts/provider-sim/CC-005-publish-provider-sim` (!—)
- **What changed:** first provider-sim contract. (1) Control and inspection API, OpenAPI 3.1: every §19.5 path, served at `/api/provider-sim/v1/X` for SRS `/sim/v1/X` (rules GET/POST/DELETE plus GET/PATCH/DELETE `/rules/{id}`, overrides, outages open/close, MM C2B payments (single or batch) and reversals, bank credits and bounces, statement download `GET /statements/{profile}/{account}?date=` as JSON, CSV or MT940, SMS and email outboxes, BoT, FIU and CRB inboxes, BoT complaint referrals, CRB disputes, insurer claim decision, list publish, `POST /clock/advance`, `POST /reset?mfi=`) and the derived SIM-006 paths (state view per MFI `GET /state`, rule, override, outage and trigger listings, inbox items and file downloads incl. CRB acceptance and rejection files, captured raw email, `GET /clock`, `GET /profiles` with finality rules, callback delivery log `GET /callbacks`, provider-call log `GET /requests`), plus `POST /events`. Callers `sim_operator` role and the `test-automation` client only; provider-sim is absent in production. Tenancy: every MFI-scoped operation takes the `mfi` query parameter (`components.parameters.Mfi`); sim_operator and test-automation are platform-level callers that may address any MFI; a caller whose token carries `mfi_id` must name that MFI, else `404 MFI_SCOPE_MISMATCH` (other tenants not disclosed); the tenant is never taken from a body. Every state-changing POST and PATCH requires `Idempotency-Key`; the four DELETEs are naturally idempotent and take none. RFC 9457 problem+json with a stable catalogue (`SIM_OPERATOR_REQUIRED`, `MFI_SCOPE_MISMATCH`, `SIM_UNKNOWN_PROFILE`, `SIM_UNKNOWN_OPERATION`, `SIM_OPERATION_NOT_SUPPORTED` (one code for control, 422, and provider surfaces, 501), `SIM_RULE_CONFLICT`, `SIM_OVERRIDE_CONFLICT`, `SIM_OUTAGE_ACTIVE`, `SIM_CLOCK_BACKWARDS`, `SIM_CLOCK_FROZEN`, `SIM_REVERSAL_WINDOW_CLOSED`, … and the chassis codes); cursor pagination; money as two-decimal strings. `ProblemDetail`, `Money`, `SignedMoney` and the provider problem-code catalogue are defined once in `common.yaml`; each provider file lists only the codes it uses. Scenario engine model: rules with match conditions, priority, `seeded` / `seed_key` for the §19.4 defaults, one-off overrides keyed on provider references, and the SIM-004 outcome palette. (2) Provider-facing surfaces, one OpenAPI 3.1 file per simulator family under `/providers/...`, called only by integration-hub (client-credentials JWT plus per-MFI `X-Sim-Api-Key`), provider-shaped (provider field names, reason codes and transaction ids: NIDA `ResponseCode`/`MatchScore`, bureau `enquiryNumber`/`responseStatus`, M-Pesa-style `OriginatorConversationID`/`ResultCode`/`TransactionID`, ISO 20022-style `endToEndId`/`transactionStatus`/`AC04`, SMS `messageId`/`groupName`, goAML-style STR) with outcome-taxonomy mapping guidance; the five SIM-MM profiles with deliberately different finality rules (final callback, interim callback, callback as evidence, status query availability, reversal window, settlement lag, statement cut-off; SIM-010), with an explicit table of what the §19.4 payout triggers 903, 904, 907 and 910 do on a profile without a status query (sim-azampesa: settled from the statement; no seeded rule is refused); §19.4 triggers named where they shape responses; SIM-EMAIL as an SMTP capture (`x-smtp`). (3) 16 callback JSON Schemas with provider txn id, receiving account or short code, status and value date, delivered only to the hub, signed `X-Sim-Signature: sha256=<hex HMAC-SHA256(secret(mfi, profile), timestamp + "." + body)>`, without an SMSS `Idempotency-Key` (each delivery has its own `X-Sim-Delivery-Id`; a duplicate callback is a new delivery with the same body and provider transaction id, deduplicated by the hub adapter); success callbacks require the provider transaction id and value date; plus the SIM-004 variants (duplicate, late, out-of-order, malformed, unsigned, none). (4) SIM-011 interim formats versioned in the repository with a version identifier (`formatId` + `formatVersion`, or the STR namespace and root attribute) that both the SMSS generator and the simulator validator reference; an official format (OI-25) is a new schema version. (5) `reporting-view.yaml` declaring no reporting columns (test double, synthetic data, absent in production). No new event schema: provider-sim publishes `exception.Raised` / `exception.Resolved`, `platform.UsageReported` and audit records with the smss-chassis and audit schemas and consumes `exceptions.StatusChanged`.
- **CR #6:** provider-sim's part is answered by `409 SIM_CLOCK_FROZEN` when `SMSS_SIMULATED_TIME_ENABLED` is `false`; the row is jointly owned with smss-chassis and stays OPEN until smss-chassis answers its part.
- **Open items** (details in `services/provider-sim/CONTRACTS.md`): simulator credential provisioning; HMAC secret sharing; clock propagation to the chassis clock (with smss-chassis#11); hub callback endpoint and timestamp tolerance (integration-hub#01 not published); how SIM-BOT obtains compliance-reporting's return templates (FR-CMP-003); test-automation client carrying the sim_operator role for clock advance; interim format content review; screen map (G8).
- **What consumers must do:** code and stub against the published files. integration-hub builds its simulator adapters for the 13 ports against `providers/*.yaml`, maps provider codes to the outcome taxonomy, applies the SIM-MM finality rules per profile, verifies callback signatures per `callbacks/README.md`, keeps its callback intake out of the chassis IdempotencyFilter and deduplicates callbacks on the provider transaction id, and sends the per-MFI credential. qa-e2e drives scenarios through `/api/provider-sim/v1` (rules, overrides, outages, triggers, outbox and inbox inspection, `POST /clock/advance`, `POST /reset`) with the `test-automation` client and Idempotency-Keys. web-workspace builds the simulator console (web-workspace#23) on the control API. compliance-reporting generates BoT returns and the CRB monthly file against `formats/bot-returns/1.0.0` and `formats/crb-monthly-file/1.0.0` and imports the acceptance and rejection files. aml generates STRs against `formats/str-goaml/1.0.0/str.xsd`. Mark `N/A` with a reason if unused.
- **Old version removal (BREAKING only):** n/a

**Consumer adoption**

- [ ] aml: PENDING — — —
- [ ] compliance-reporting: PENDING — — —
- [ ] integration-hub: PENDING — — —
- [ ] qa-e2e: PENDING — — —
- [ ] web-workspace: PENDING — — —

### CC-006 — Publish the documents contract (OpenAPI, TemplatePublished event, reporting view)

- **Owner:** documents
- **Contract file(s):** `services/documents/contracts/openapi.yaml`, `services/documents/contracts/events/TemplatePublished.json`, `services/documents/contracts/events/examples/TemplatePublished.example.json`, `services/documents/contracts/reporting-view.yaml`
- **Kind / version:** ADDITIVE (first publication), API `/api/documents/v1` 1.0.0, `documents.TemplatePublished` `event_version` 1, reporting view version 1
- **Source:** documents#01 / FR-SHR-060, FR-SHR-061, FR-SHR-062, NFR-RET-001 / D-03, D-04, D-09, D-12, D-23, D-24 / OI-06 / proposal G8
- **Contract MR:** `contracts/documents/CC-006-publish-documents` (!—)
- **What changed:** first documents contract. OpenAPI 3.1: `POST /documents` (multipart `file` + JSON `metadata`; owning service clients only, `owner_service` = caller's client id) stores version 1 after a synchronous virus scan, content-based type check, size check and image compression, encrypted with the MFI's key; metadata `mfi_id` (from the token, read-only), owner record (`owner_service`, `owner_type`, `owner_id`), `document_type`, version, `sha256`, `size_bytes`, `uploaded_by`, `retention_class`, plus content type, compression and scan details; `access.read_roles` / `access.read_clients` / `access.restricted` set by the owner decide who else may read and who may learn the document exists (others get `404 NOT_FOUND`, lists omit the document). `GET /documents` (cursor list by owner record, type, retention class, creation range), `GET /documents/{id}`, `GET /documents/{id}/content?version=` (user downloads audited as SENSITIVE_VIEW [Default]), `POST /documents/{id}/versions` (owning service only, `403 DOCUMENT_OWNER_REQUIRED`), `GET /documents/{id}/versions`. `GET /retention-classes` (whole list, not paginated): `retention_class` is a configured code (`422 UNKNOWN_RETENTION_CLASS`), [Default] list from NFR-RET-001, provisional until counsel (OI-06). Templates (FR-SHR-061): PLATFORM scope (`sse-operator`, token without `mfi_id`, the only platform-level caller; stored in smss-chassis G1 global tables without `mfi_id`) and MFI scope (`mfi-admin`, tenant-scoped, overrides the platform default for that MFI); `POST /templates` stores a `PENDING_APPROVAL` version (body `XHTML_MUSTACHE`, `data_schema`, `sample_data`) and raises an institution-iam approval task (type `documents.template.publish`) on behalf of the user; on `institution.TaskDecided` documents acts only after checking tenant, `task_id` = stored `approval_task_id`, `PENDING_APPROVAL` status and approver ≠ maker (else ignores the event and raises `TEMPLATE_DECISION_REJECTED`; PLATFORM versions approved only by a second `sse-operator`); approved → `PUBLISHED`, previous `SUPERSEDED`, `documents.TemplatePublished` emitted; `GET /templates` (incl. `effective_only`), `GET /templates/{id}`, `GET /templates/{id}/versions`, `GET /templates/{id}/versions/{v}` (body), `POST /templates/{id}/versions/{v}:preview` (PDF, stores nothing, no `Idempotency-Key`). `POST /renders`: template type (KFS, AGREEMENT, GUARANTOR_DISCLOSURE, REFUSAL_LETTER, NOTICE, STATEMENT, SETTLEMENT_DECLARATION, OPENING_BALANCE_CERTIFICATE) + `variant` + language (`en`/`sw`) + optional pinned `template_version_id` (default: MFI's current, else platform's) + `data` (validated against the version's `data_schema`) → stored PDF/A document (or the next version of `document_id`) and the template version used. Renderer sandbox for render and preview: only `data:` URIs and bundled fonts and images, no DOCTYPE or XML entities, no unescaped placeholders, no network egress; violations refused at submission with `422 TEMPLATE_INVALID`. `POST /events` (chassis inbox: `institution.TaskDecided` for documents' own tasks, `exceptions.StatusChanged`). Every state-changing POST requires `Idempotency-Key` (not `POST /events`, not `:preview`); for multipart uploads documents binds the key to the file SHA-256 and metadata part. No PUT, PATCH or DELETE (versions immutable; disposal is an internal reviewed batch, NFR-RET-002). Tenant from the token only; no request schema has `mfi_id`, and a body that carries one is refused with `400 MFI_ID_NOT_ACCEPTED`. Upload problems: `422 DOCUMENT_INFECTED`, `413 DOCUMENT_TOO_LARGE` (PDF > 20 MB [Default]), `422 IMAGE_NOT_COMPRESSIBLE` (cannot reach ≤ 1 MB [Default]), `415 UNSUPPORTED_MEDIA_TYPE`, `422 CONTENT_HASH_MISMATCH`, `503 SCANNER_UNAVAILABLE`; template problems `TEMPLATE_ROLE_REQUIRED`, `TEMPLATE_INVALID`, `TEMPLATE_APPROVAL_PENDING`, `TEMPLATE_NOT_FOUND`, `TEMPLATE_DATA_INVALID`, `RENDER_FAILED`; catalogue in `components.x-problem-codes`. Event `documents.TemplatePublished` v1 (§18.3 envelope, own enum definitions, example only in `events/examples/`): one event per MFI whose effective template changed, always under that MFI's `mfi_id` (an MFI version → its MFI; a platform version → every MFI without its own version), `aggregate_id` `<type>:<variant>:<language>`, payload `template_id`, `template_version_id`, `template_type`, `variant`, `language`, `version`, `scope`, `body_format`, `body_sha256`, `published_at`. Reporting view: tenant tables `document` (with `access_restricted`), `document_version`, `template`, `template_version` and G1 global tables `platform_template`, `platform_template_version` (no content, file names, access lists, storage keys or template bodies). documents also publishes `exception.Raised` / `exception.Resolved`, `platform.UsageReported` and audit records with the chassis schemas.
- **Open items** (details in `services/documents/CONTRACTS.md`): institution-iam dependency for template maker-checker (TaskDecided consumer list, task type `documents.template.publish`, platform checker for sse-operator tasks, documents as trusted on-behalf-of client; carried as a blocker in documents#05, which raises the change request); per-MFI fan-out of platform publishes; `XHTML_MUSTACHE` body format; template ownership versus customer-origination#20; notice variant catalogue; retention periods and type-to-class mapping (OI-06) and relationship-end signal; uncompressible image rule and non-image/PDF types and limits (documents#04); chassis multipart cap; uploads only through the owning service; branch scope and per-user rules left to owners (audit export download); usage meter list (D-23); executable contract test lands in documents#02; screen map (G8).
- **What consumers must do:** code and stub against the published files. customer-origination renders KFS, agreement, guarantor disclosure and refusal letter with `POST /renders` and uploads KYC files with `POST /documents`; loan-servicing renders statements, settlement declarations and notices; collections renders recovery notices and consumes `documents.TemplatePublished` for dfa-sync (D-12), reading bodies with `GET /templates/{id}/versions/{v}` and bootstrapping with `GET /templates?effective_only=true`; finance stores financial statements and period-close packs; compliance-reporting stores return files, decision letters and board packs, and its reporting projector reads only the columns in `reporting-view.yaml` and hides `access_restricted` rows (and `owner_service = 'aml'` rows) from roles not entitled; aml stores case documents and STR files with AML-only `read_roles` and `access.restricted`; institution-iam renders the opening-balance certificate and stores BoT submission letters (the maker-checker dependency on institution-iam is an open item raised by documents#05, not part of this adoption line); migration-service stores validation reports and certificate evidence; audit stores export files with `POST /documents` and sets `ExportJob.document_id`; notifications reads stored documents it attaches (e.g. statements) with `GET /documents/{id}/content` when the owner lists it in `access.read_clients`; cdc-relay replicates the tables and columns in `reporting-view.yaml` (tenant and G1 global tables) to the reporting projector; web-workspace builds document lists, downloads and the template administration screen with preview (web-workspace#21). Every caller picks `retention_class` from `GET /retention-classes` and sends `Idempotency-Key` on every state-changing POST. Mark `N/A` with a reason if unused.
- **Old version removal (BREAKING only):** n/a

**Consumer adoption**

- [ ] aml: PENDING — — —
- [ ] audit: PENDING — — —
- [ ] cdc-relay: PENDING — — —
- [ ] collections: PENDING — — —
- [ ] compliance-reporting: PENDING — — —
- [ ] customer-origination: PENDING — — —
- [ ] finance: PENDING — — —
- [ ] institution-iam: PENDING — — —
- [ ] loan-servicing: PENDING — — —
- [ ] migration-service: PENDING — — —
- [ ] notifications: PENDING — — —
- [ ] web-workspace: PENDING — — —

### CC-007 — Publish the rule-engine contract (OpenAPI, RuleVersionApproved event, reporting view)

- **Owner:** rule-engine
- **Contract file(s):** `services/rule-engine/contracts/openapi.yaml`, `services/rule-engine/contracts/events/RuleVersionApproved.json`, `services/rule-engine/contracts/events/examples/RuleVersionApproved.example.json`, `services/rule-engine/contracts/reporting-view.yaml`
- **Kind / version:** ADDITIVE (first publication), API `/api/rule-engine/v1` 1.0.0, `rule.RuleVersionApproved` `event_version` 1, reporting view version 1
- **Source:** rule-engine#01 / FR-SHR-010, FR-SHR-011, FR-SHR-012, FR-SHR-013, FR-SHR-014, NFR-PERF-002 / D-03, D-04, D-09, D-12, D-23, D-24 / OI-01, OI-02 / proposals G1, G8
- **Contract MR:** `contracts/rule-engine/CC-007-publish-rule-engine` (!—)
- **What changed:** first rule-engine contract. Model: a rule (`rule_key`, e.g. `BR-COL-001`, sub-keys `<row id>.<PARAM>` for multi-parameter §4.2 rows; category, `value_type`, enforcing services) and rule versions with the FR-SHR-010 fields (rule key, jurisdiction `TZ-MAINLAND`/`TZ-ZANZIBAR`, `provider_types[]` (institution-iam provider type codes or `*`), value or table, unit, source citation, `effective_from` inclusive / `effective_to` exclusive, `approval_ref`, `created_by`, `approved_by[]`) plus bilingual title / statement / block message, `submitted_by` (= `created_by`), `submission_no`, `return_reason`, an optional check, `mfi_may_tighten` with `tighten.direction`, `pending_confirmation` (OI-02); `rule_version` is an integer, gapless per key across jurisdictions, so `rule_key` + `rule_version` identifies one version. Platform rules and versions in smss-chassis G1 global tables (no `mfi_id`); MFI tightenings tenant-scoped. OpenAPI 3.1: `POST /evaluate` (rule keys + optional facts + `as_of` → `decision` ALLOW/BLOCK and per rule `rule_key`, `rule_version`, `tightening_version`, value (typed by `value_type`: rates as Decimal strings, money as Money strings with exactly two decimals), unit, `value_origin`, outcome VALUE/PASS/BLOCK with `reason_code`, `lookup_result`, citation, `pending_confirmation`; changes nothing, no `Idempotency-Key`, p95 < 50 ms from cache; MFI tokens get jurisdiction and provider type from the institution-iam tenant directory, platform tokens send them, else `400 EVALUATION_CONTEXT_INVALID`; a BLOCK is a 200 and callers answer `422 RULE_BLOCKED` with `rule_key`/`rule_version` from their own APIs; `422 UNKNOWN_RULE_KEY`, `NO_RULE_VERSION_IN_FORCE`, `FACT_INVALID`). Reads: `GET /rules` (search, category, jurisdiction, provider type, enforcing service, tightenable, has-upcoming), `GET /rules/{key}`, `GET /rules/{key}/versions`, `GET /rules/{key}/versions/{v}` (non-approved versions only for SSE compliance administrators), `GET /rules/{key}/versions/{v}/explanation` (explain API, en/sw by `Accept-Language`, also for ended versions, optional `tightening_version`), `GET /upcoming-rules` (approved future-dated versions with `days_remaining` on the chassis clock, FR-SHR-014), `GET /effective-rules` (values the token's MFI is evaluated under). Administration (`sse-compliance-admin`): `POST /rules`, `POST /rules/{key}/versions` (draft), `PATCH …/versions/{v}` (draft or returned), `POST …/versions/{v}:submit` (institution-iam task `rule-engine.rule-version.activate`, business key with `submission_no`; `409 RULE_VERSION_OVERLAP`, `422 EFFECTIVE_DATE_IN_PAST`, `503 APPROVAL_TASK_UNAVAILABLE`), `POST …/versions/{v}:discard`; PATCH, submit and discard only by the version's maker (`created_by`, else `403 RULE_VERSION_MAKER_ONLY`) and with `If-Match` (`428 IF_MATCH_REQUIRED`, `412 VERSION_CONFLICT`). MFI tightening (`mfi-admin`): `POST /tightenings` (stricter value or revert to platform; not tightenable or not stricter → `422 RULE_BLOCKED`; task `rule-engine.tightening.activate` no draft, the requester is the maker; approved by a second, different mfi-admin; request needs exactly one of a stricter value or `revert_to_platform: true`; `409 TIGHTENING_PENDING`, `409 MFI_SUSPENDED` / `MFI_READ_ONLY` from the chassis MFI status guard), `GET /tightenings`, `GET /tightenings/{id}`. `POST /events` (chassis inbox: `institution.TaskDecided` for rule-engine's own tasks, acted on only after checking tenant, `task_id` = `approval_ref`, `PENDING_APPROVAL`, approver and `on_behalf_of` ≠ `created_by` and its own guard, else `RULE_DECISION_REJECTED`; an approval after `effective_from` does not activate the record: it becomes `RETURNED` with `return_reason` `EFFECTIVE_DATE_PASSED` and `RULE_DECISION_REJECTED` is raised ([Default], dates never moved); `exceptions.StatusChanged`). Every state-changing POST and PATCH requires `Idempotency-Key` (not `/evaluate`, not `/events`); no DELETE. Tenant from the token only; a body `mfi_id` is refused with `400 MFI_ID_NOT_ACCEPTED`. Event `rule.RuleVersionApproved` v1 (§18.3 envelope, own enum definitions, example only in `events/examples/`): emitted at approval (also future-dated), one event per affected MFI under its `mfi_id` (a tightening → its MFI; a platform version → every MFI whose jurisdiction and provider type it covers), `aggregate_id` = `rule_key`, `value_date` = `effective_from`, payload `rule_key`, `rule_version`, `rule_version_id`, `scope`, `tightening_version`, `jurisdiction`, `provider_types`, `effective_from`, `effective_to`, `value_type`, `unit`, `effective_value`, `platform_value` (required, nullable), `value_origin` (`scope` and `value_origin` share one enum; values typed by `value_type`), `pending_confirmation`, `source_reference`, `approval_ref`, `approved_at`. Reporting view: G1 tables `rule`, `rule_version` (approved only; version column `rule_version`) and tenant table `mfi_tightening`, with the columns that change over the lifecycle listed. rule-engine also publishes `exception.Raised` / `exception.Resolved`, `platform.UsageReported` (meter `rule-engine.evaluations` [Default]) and audit records with the chassis schemas.
- **Decided by the developer (CC-007):** FR-SHR-011 = maker plus one different checker; role `sse-compliance-admin`; the list of tightenable §4.2 rules stays a [Default] pending counsel.
- **Open items** (details in `services/rule-engine/CONTRACTS.md`): institution-iam dependency for maker-checker (the `sse-compliance-admin` role, task types, platform tasks and their envelope `mfi_id`, rule-engine as trusted on-behalf-of client; raised by rule-engine#05); provider-type list in institution-iam differs from SHARED-CORE §2.1 (raised by rule-engine#03); jurisdiction code mapping; [Default] list of tightenable §4.2 rules and directions (pending counsel); keys outside §4.2 requested through change requests; integer `rule_version` versus smss-loan-math's `String`; evaluate semantics and the chassis `IdempotencyFilter` exemption; effective-date rules, late approval returned instead of activated, tightening lapse; MFI status guard codes; per-MFI fan-out; seeded rule set approval (OI-01, OI-02) and Kiswahili texts; usage meter (D-23); executable contract test lands in rule-engine#02; screen map (G8).
- **What consumers must do:** code and stub against the published files, call `POST /evaluate` instead of using a constant, and record `rule_key` + `rule_version` (and `tightening_version` when not null) on every decision (FR-SHR-012); when evaluate says BLOCK, refuse with `422 RULE_BLOCKED` carrying the blocking rule. Mark `N/A` with a reason if unused. Each line below exists for this reason:
  - aml — records the rule key and version of its risk factors and weights (aml#03, blocked by rule-engine#01).
  - cdc-relay — routes `rule.RuleVersionApproved` to collections and replicates the `reporting-view.yaml` tables (G1 and tenant).
  - collections — evaluates BR-COL-* (CONTRACTS.md) and consumes `rule.RuleVersionApproved` for dfa-sync (D-12), bootstrapping an MFI with `GET /effective-rules`.
  - compliance-reporting — evaluates BR-CMP-* (CONTRACTS.md); its reporting projector reads only the columns in `reporting-view.yaml` (D-09).
  - customer-origination — evaluates the product, fee and origination rules BR-MEM-001–005 and BR-ORG-* (CONTRACTS.md).
  - exceptions-recon — takes exception SLAs and close-blocking from evaluate (exceptions-recon#03, #04).
  - finance — evaluates BR-FIN-*, BR-LSV-007, BR-LSV-010 (CONTRACTS.md).
  - institution-iam — evaluates BR-INS-* (CONTRACTS.md); the maker-checker dependency on institution-iam is an open item raised by rule-engine#05, not part of this line.
  - loan-servicing — evaluates BR-LSV-* and passes the values (rounding, tolerance, bands, allocation order) to smss-loan-math (CONTRACTS.md, SPEC).
  - migration-service — takes materiality, hypercare and replay parameters with key and version (migration-service#05, #07, #10).
  - notifications — records BR-MEM-006 on the marketing-consent check (notifications#07).
  - qa-e2e — suites #06 and #09 drive rule-dependent flows (blocked by rule-engine#01).
  - sector-reports — evaluates suppression thresholds and the age band with a platform-level token, sending `jurisdiction` and `provider_type` (sector-reports#03, #04, #05).
  - web-workspace — rule list, upcoming-rule countdown, explain panel, rule-version administration and MFI tightening screens (web-workspace#21); support-access maximum (web-workspace#22).
- **Old version removal (BREAKING only):** n/a

**Consumer adoption**

- [ ] aml: PENDING — — —
- [ ] cdc-relay: PENDING — — —
- [ ] collections: PENDING — — —
- [ ] compliance-reporting: PENDING — — —
- [ ] customer-origination: PENDING — — —
- [ ] exceptions-recon: PENDING — — —
- [ ] finance: PENDING — — —
- [ ] institution-iam: PENDING — — —
- [ ] loan-servicing: PENDING — — —
- [ ] migration-service: PENDING — — —
- [ ] notifications: PENDING — — —
- [ ] qa-e2e: PENDING — — —
- [ ] sector-reports: PENDING — — —
- [ ] web-workspace: PENDING — — —
