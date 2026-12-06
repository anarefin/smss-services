# audit – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

None listed in §18.2. Every service still exposes `/events` (inbox endpoint for the relay) and health/readiness/metrics (NFR-OPS-001). The endpoints derived from SPEC.md and the decisions are published in `services/audit/contracts/openapi.yaml` (CC-004).

## Published contract files (CC-004)

| File | Content |
|---|---|
| `contracts/openapi.yaml` | OpenAPI 3.1, base path `/api/audit/v1`, every endpoint below; problem-code catalogue in `components.x-problem-codes`, per-operation codes in `x-problem-codes`; hash-chain algorithm `SMSS-AUDIT-CHAIN-1` in `info.description` |
| `contracts/events/AuditRecord.json` | JSON Schema 2020-12 of one audit record: the §18.3 envelope (`smss-chassis/events/EventEnvelope.json`) with `event_type` `audit.RecordWritten`, version 1, and the record as payload. The smss-chassis audit writer produces it, cdc-relay delivers it to `POST /audit-records` |
| `contracts/reporting-view.yaml` | Stable column list of the `audit` tables for the reporting projector (D-09), `view_version: 1` |

### Endpoints (CC-004)

All under `/api/audit/v1`. `POST /audit-records`, `POST /exports` and `POST /root-hashes/{date}/verifications` require `Idempotency-Key`; on `POST /audit-records` it must equal the record's `record_id` (else `422 IDEMPOTENCY_KEY_MISMATCH`). `POST /events` is the chassis inbox, idempotent by `event_id`. Errors are RFC 9457 problem+json with stable codes; lists are cursor-paginated (`?limit&cursor`, max 500, `{items, next_cursor}`) with explicit filters. Search, export and root-hash reads take the tenant from the token's `mfi_id` only. No endpoint updates or deletes a record.

| Area | Endpoints | Callers | Requirements |
|---|---|---|---|
| Record delivery | POST /audit-records (`Idempotency-Key` = `record_id`; `record_id` unique across all tenants; duplicate check on the payload as received) | cdc-relay only (client-credentials JWT) | FR-SHR-070, D-03 |
| Search | GET /audit-records (required `occurred_from`/`occurred_to`; filters actor_id, actor_type, action (repeatable), action_detail, entity_type, entity_id, source_service, ip_address, device_id, correlation_id, support_access_grant_id); GET /audit-records/{recordId} | internal-auditor, bot-examiner, external-auditor; sse-operator for the platform tenant only (proposal, see open items) | FR-SHR-072 |
| Export | POST /exports (filters + format `CSV` or `JSONL`); GET /exports; GET /exports/{exportId} (status, document_id, file digest, manifest of root hashes for the days covered) | as search | FR-SHR-072 |
| Root hashes | GET /root-hashes?from_date&to_date; GET /root-hashes/{partitionDate} (root hash, previous root hash, record count, WORM object reference, latest verification); POST and GET /root-hashes/{partitionDate}/verifications | reads as search; POST (start a verification) internal-auditor only, plus audit's own nightly scheduler in-process | FR-SHR-071 |
| Event inbox | POST /events (smss-chassis EventsEndpoint) | cdc-relay only | §17.1, D-30 |

List and search endpoints (G8) are derived from SPEC.md and web-workspace#19 (audit search, export and read-only roles): the web-workspace#01 screen map is not published yet. Screens that need more get them by a change request and a later CC.

## Events this package publishes

None in the §18.4 catalogue. audit publishes no event of its own; it writes its own audit records (exports, verification runs) through the smss-chassis audit writer and publishes `exception.Raised` / `exception.Resolved` (e.g. `AUDIT_CHAIN_BROKEN`) and `platform.UsageReported` with the smss-chassis schemas.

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

## Open items (CC-004)

Every **[Default]** below is a configuration parameter of audit, not a hard-coded value; a later decision changes data, not code.

- **Visibility classes and tipping-off (decided by the developer, CC-004; aml#04, audit#05).** Every record carries `visibility_class` (`STANDARD`, `AML_RESTRICTED`). [Default], configurable (`audit.visibility.hidden-classes` per role): `bot-examiner` does not see `AML_RESTRICTED` records in search, record read or export, and nothing reveals that they exist. Still open: (a) `external-auditor` is given the same default as `bot-examiner` (hidden), as the conservative choice; confirm. (b) `internal-auditor` sees every class by default (SHARED-CORE §3.2 gives R (M) on AML case / STR); confirm. (c) audit forces `AML_RESTRICTED` on every record whose `source_service` is `aml` ([Default], configurable); producers other than aml (web-workspace for AML screen views) must set the class themselves. (d) The chain covers every class, so for a role with hidden classes audit leaves out `seq`, `previous_record_hash` and `record_hash` (record views, CSV and JSONL exports), `record_count` (`DailyRoot`) and `records_checked` and `first_broken_seq` (`Verification`). Because the chain algorithm is published, a day root would let such a role recompute the chain from the records it sees and learn from a mismatch that hidden records exist (a tipping-off oracle), so audit also leaves out every chain commitment for those roles: `root_hash`, `previous_root_hash` and the whole `worm` reference (`DailyRoot`), `root_hash`, `previous_root_hash` and `worm_object_key` (each export manifest day, `ManifestDay`) and `computed_root_hash` and `stored_root_hash` (`Verification`). Those roles see only each day, its sealed status and the verification status and result; audit verifies over the full chain on the server.
  - **Consequence, needs a decision:** a BoT examiner or external auditor cannot verify integrity independently at all: with no record hashes, root hashes or WORM reference they can neither recompute the chain from a filtered export nor check a root against WORM, and only see audit's own verification status and result. This conflicts with audit#05 ("comes with the day root hashes so the examiner can verify integrity"). The later-CC option is a per-visibility-class chain (a separate chain and root per class) or a Merkle root over the visible classes, so an examiner can verify the STANDARD records end to end without learning anything about hidden ones; it needs a decision before audit#04 / audit#05 are built.
  - **Residual signal (closed for roles with hidden classes):** the empty-day root is `SHA-256(previous_root_hash || "\n" || partition_date)`, which anyone who knows the previous root can compute; on a day with no visible records a differing root would show that hidden records exist. Roles with hidden classes no longer receive any root, so they cannot run this check. Any later CC that gives them roots again (per-class chain or Merkle root above) must make sure no root they see covers hidden records.
- **Export formats (decided by the developer, CC-004; audit#05).** `CSV` and `JSONL`, layout in `POST /exports`. CSV cells starting with `=`, `+`, `-`, `@`, tab or CR are prefixed with a single quote (OWASP CSV injection) in every free-text column, JSON-string columns included. Limits [Default], configurable: search and export range `audit.search.max-range-days` 366; `audit.export.max-records` 1 000 000; examiners and external auditors list only their own exports.
- **Export file storage (audit#05).** The ticket says the file is stored through documents; documents#01 has not published its contract, so `ExportJob.document_id` is published but how the file is uploaded and downloaded is not. Consumer expectation on documents: an endpoint to store a service-generated file for an MFI and a download a role-checked user can call. If documents#01 does not provide it, audit raises a change request or a later CC changes the export to serve the file itself.
- **Tenant of a relay delivery (decided by the developer, CC-004; audit#03).** `POST /audit-records` is relay-only (client `cdc-relay`); the tenant is the record's `mfi_id`, which must equal the envelope `mfi_id`, else `422 AUDIT_MFI_MISMATCH`. Open question to confirm with the architecture owner: that this is acceptable under §18.1 "tenant from the token only" (the relay's token has no tenant).
- **Platform records without an MFI (audit#03).** SSE users' actions on platform data and failed logins that resolve to no MFI have no tenant, but every table needs `mfi_id NOT NULL`. Convention published here: `scope: PLATFORM` and `mfi_id` = the configured platform tenant id `audit.platform-mfi-id` ([Default] `00000000-0000-7000-8000-000000000000`, a UUIDv7 that institution-iam never issues); only `sse-operator` can search them. Needs confirmation by institution-iam (never issue that id) and the architecture owner.
- **`sse-operator` read access (proposal, needs sign-off; audit#05).** The contract lets `sse-operator` search, read and export, and read root hashes of, `scope: PLATFORM` records only (never MFI records; it cannot start a verification). This goes beyond audit#05 ("Only internal auditor and BoT examiner roles may search and export") and needs product-owner sign-off; if refused, the role is removed from configuration and platform records are read by no one through the API.
- **Starting a verification.** `POST /root-hashes/{date}/verifications` is open to `internal-auditor` only ([Default], configurable); the read-only roles (`bot-examiner`, `external-auditor`) and `sse-operator` get `403 AUDIT_ROLE_REQUIRED` and read results only. audit's scheduler verifies every day in-process, including platform-tenant days.
- **Relay idempotency.** `POST /audit-records` requires `Idempotency-Key` equal to `record_id` (`422 IDEMPOTENCY_KEY_MISMATCH` otherwise). `record_id` is unique across all tenants: the same id under another `mfi_id` is `409 AUDIT_RECORD_CONFLICT`, never a second row (reporting view key `record_id`). The duplicate check compares the canonical payload as received, before audit forces `AML_RESTRICTED` on records from aml, so a normal redelivery is never a `409`.
- **Partition day and late records.** `partition_date` is the EAT day of audit's append time, so a late delivery joins the current day with its original `occurred_at` (audit#04); search filters by `occurred_at`.
- **Login records (D-03).** LOGIN / LOGIN_FAILED come from the Keycloak event listener configured by institution-iam and are written through the same record schema with `source_service` `institution-iam`; how the listener writes to an audit_outbox is institution-iam's to publish.
- **smss-chassis `AuditEntry` differences.** The chassis record (`action`, `entityType`, `entityId`, `before`, `after`, `ipOrDevice`; writer adds actor, mfi_id, timestamp) does not yet carry: `record_id`, `scope`, `source_service`, `action_detail`, separate `ip_address` / `device_id` (one `ipOrDevice` today), `user_agent`, `visibility_class`, `context`, and the structured `actor` (type, user_id, username, roles, client_id, on_behalf_of, support_access_grant_id). smss-chassis#09 adopts these (`AuditEntry` is INCUBATING, members may be added).
- **Screen map (G8).** List/search endpoints are derived from SPEC.md and web-workspace#19 because web-workspace#01 has not published its screen map; the screen list still needs product-owner sign-off.
