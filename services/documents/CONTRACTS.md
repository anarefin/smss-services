# documents – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

None listed in §18.2. Every service still exposes `/events` (inbox endpoint for the relay) and health/readiness/metrics (NFR-OPS-001). The endpoints derived from SPEC.md, the decisions and the callers' needs are published in `services/documents/contracts/openapi.yaml` (CC-006).

## Published contract files (CC-006)

| File | Content |
|---|---|
| `contracts/openapi.yaml` | OpenAPI 3.1, base path `/api/documents/v1`, every endpoint below; problem-code catalogue in `components.x-problem-codes` (`source: chassis` marks chassis codes), per-operation codes in `x-problem-codes`; tenancy, read access, upload limits and template flow in `info.description` |
| `contracts/events/TemplatePublished.json` | JSON Schema 2020-12 of `documents.TemplatePublished` version 1 in the §18.3 envelope (`smss-chassis/events/EventEnvelope.json`), with its own enum definitions (the OpenAPI file defines the same values in its components) |
| `contracts/events/examples/TemplatePublished.example.json` | The only example, the contract-test fixture: it must validate against the schema (with the chassis envelope) and the negative variants must not |
| `contracts/reporting-view.yaml` | Stable column list of the `documents` tables for the reporting projector (D-09), `view_version: 1` |

### Endpoints (CC-006)

All under `/api/documents/v1`. Every state-changing POST requires `Idempotency-Key`; `POST /events` (chassis inbox, idempotent by `event_id`) and `POST /templates/{id}/versions/{v}:preview` (stores and changes nothing) take none; for multipart uploads documents binds the key to the file SHA-256 and the metadata part, because the chassis filter does not hash multipart bodies. There is no PUT, PATCH or DELETE: versions are immutable, a correction is a new version, and disposal at end of retention is an internal reviewed batch (NFR-RET-002). Errors are RFC 9457 problem+json with stable codes; lists are cursor-paginated (`?limit&cursor`, max 500, `{items, next_cursor}`). Tenant from the token's `mfi_id` only; no request schema has `mfi_id`, and a body that sends one is refused with `400 MFI_ID_NOT_ACCEPTED` (institution-iam precedent); `sse-operator` without `mfi_id` is the only platform-level caller and handles PLATFORM templates only, which live in smss-chassis G1 global tables (no `mfi_id`); MFI-scope templates, documents and versions are tenant-scoped. Rendering and preview run in a sandbox that resolves no external resource (only `data:` URIs and bundled fonts and images; no DOCTYPE or XML entities; no network egress).

| Method and path | Purpose | Callers |
|---|---|---|
| `POST /documents` (multipart: `file` + `metadata`) | Upload version 1: scan, type and size check, image compression, per-MFI encryption; metadata mfi_id, owner record, type, version, sha256, size, uploaded by, retention class (FR-SHR-060, FR-SHR-062) | owning services (client credentials) |
| `GET /documents?owner_type&owner_id&owner_service&document_type&retention_class&created_from&created_to` | List by owner record and filters (G8, derived) | web-workspace users with a read role; services |
| `GET /documents/{id}` | Metadata and current version | same |
| `GET /documents/{id}/content?version=` | Download (user downloads audited as SENSITIVE_VIEW [Default]) | same |
| `POST /documents/{id}/versions`, `GET /documents/{id}/versions` | New version (owning service only) and version history | owning service; readers |
| `GET /retention-classes` | Configured retention-class codes and provisional periods (OI-06); the whole list, not paginated | any |
| `POST /templates`, `GET /templates`, `GET /templates/{id}`, `GET /templates/{id}/versions`, `GET /templates/{id}/versions/{v}` | Submit a version for maker-checker approval, list and read templates and versions (FR-SHR-061, web-workspace#21) | mfi-admin (MFI scope), sse-operator (PLATFORM); readers incl. collections |
| `POST /templates/{id}/versions/{v}:preview` | Preview as PDF, not stored, no `Idempotency-Key` (web-workspace#21) | mfi-admin, sse-operator |
| `POST /renders` | Render template type + variant + language (+ optional pinned `template_version_id`) with `data` to a stored PDF/A document; returns the document and the template version used | business services |
| `POST /events` | Chassis inbox: `institution.TaskDecided` (own tasks), `exceptions.StatusChanged` | cdc-relay |

## Events this package publishes

None in the §18.4 catalogue. From the decisions: `documents.TemplatePublished` (D-12, schema `contracts/events/TemplatePublished.json`, CC-006) and the chassis events below.

## Events this package consumes

None in the §18.4 catalogue. From the decisions: `exceptions.StatusChanged` (D-04) and, for template maker-checker, `institution.TaskDecided` (D-24) for tasks whose `source_service` is documents (see open items: institution-iam does not yet list documents as a consumer).

## Synchronous dependencies (calls out)

- MinIO/S3 (versioned buckets)
- Vault Transit (per-MFI keys)
- self-hosted virus scanner with internal signature mirror

## Contract additions from DECISIONS.md (binding)


### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| documents.TemplatePublished | collections | template, language, version | D-12 |
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/documents/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.

## Open items (CC-006)

Every **[Default]** below is a configuration parameter of documents, not a hard-coded value; a later decision changes data, not code.

- **Templates: scope and maker-checker (decided by the developer, CC-006; documents#05).** Two scopes: PLATFORM (maintained by `sse-operator`, token without `mfi_id`, stored in smss-chassis G1 global tables without `mfi_id`, like institution-iam's holidays) and MFI (maintained by `mfi-admin`, tenant-scoped rows that override the platform default for that MFI only). Rendering uses the MFI's published version, else the platform default. Every version is published only after approval through institution-iam generic approval tasks (D-24): documents raises `POST /tasks` on behalf of the submitting user, type `documents.template.publish`, business key `documents:template-version:<template_version_id>`, deep link `/settings/templates/<template_id>/versions/<version>`; the decision arrives as `institution.TaskDecided` on `POST /events`.
  - **Checks before acting on `institution.TaskDecided` (security).** documents acts only if (1) the envelope `mfi_id` equals the template's tenant for an MFI-scope version, or, for a PLATFORM version, the task was raised as a platform task; (2) the payload `task_id` equals the version's stored `approval_task_id`; (3) the version is `PENDING_APPROVAL`; (4) the approver (and any `on_behalf_of`) is not the version's maker. Otherwise it ignores the event (the inbox row still commits) and raises `exception.Raised` `TEMPLATE_DECISION_REJECTED`. PLATFORM versions are approved only by a second `sse-operator`.
  - **Dependency on institution-iam, not yet in its contract (CC-003).** A contract run may not add rows to `contracts/CHANGE-REQUESTS.md`, so documents#05 carries a blocker to raise this change request to institution-iam before it is built:
    1. `institution.TaskDecided`'s consumer list must include documents, so cdc-relay routes the event to documents (today: customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, rule-engine).
    2. The task type `documents.template.publish` must be registered in institution-iam's server-side task registry for `source_service` documents, with its required permission ([Default] proposal: a template-approval permission held by a second `mfi-admin`).
    3. Platform-level tasks raised for an `sse-operator` (no `mfi_id`) need a platform checker: another `sse-operator`, never the maker; CC-003 does not say whether platform tasks exist.
    4. institution-iam must accept documents raising a task on behalf of a user, i.e. documents must be a trusted service client for the on-behalf-of user claim (CC-003 `POST /tasks`).
- **TemplatePublished per MFI (decision for review, CC-006; D-12).** The event means "the effective template of this MFI changed" and is always emitted under the affected MFI's `mfi_id` (never a platform pseudo-tenant), so consumers stay inside RLS: an MFI version gives one event; a platform version is fanned out to one event per MFI without its own published version of that type, variant and language (MFI list from the institution-iam tenant directory). An MFI onboarded later receives no past events; collections loads its effective templates with `GET /templates?effective_only=true`. aggregate_id is `<type>:<variant>:<language>`, so aggregate_seq orders changes per MFI and template.
- **Template body format (decision for review, CC-006).** `XHTML_MUSTACHE`: XHTML with logic-less Mustache placeholders, rendered server-side to PDF/A ([Default] PDF/A-2b). Chosen because the same template can be rendered on the device if dfa-mobile#17 renders KFS and agreements offline (open question there). Each version carries a JSON Schema 2020-12 `data_schema` and `sample_data`. The payload is trimmed to what collections needs (template and version ids, type, variant, language, version, scope, body format, body digest, published time).
- **Renderer sandbox (security, CC-006).** Rendering and preview never resolve an external resource: only `data:` URIs and the fonts and images bundled with documents (`documents.render.bundled-assets`); no other URI scheme, no DOCTYPE or XML entity declarations, no unescaped (triple-brace) placeholders, and no network egress for the renderer. Submission refuses violations with `422 TEMPLATE_INVALID` (`errors[].code` `EXTERNAL_REFERENCE`, `DOCTYPE_NOT_ALLOWED`, `UNESCAPED_PLACEHOLDER`); a render that still asks for an outside resource fails with `500 RENDER_FAILED`.
- **Template ownership versus customer-origination (customer-origination#20).** This contract places template storage, versioning and approval in documents (FR-SHR-061, D-12). Whether KFS / agreement template versions must also be tied to a lending policy version stays with customer-origination, which can record the `template_version_id` used (returned by `POST /renders`).
- **Variants and the notice catalogue.** `variant` (default `DEFAULT`) distinguishes sub-types, mainly notice kinds; the notice catalogue (incl. the reg. 56 paper letter, notifications#05) is not defined. Other letters callers mention (BoT submission letters, decision letters, board packs, validation reports, financial statements) are not FR-SHR-061 template types: callers upload them as files, or a later ADDITIVE CC adds template types.
- **Retention classes (decided by the developer, CC-006; OI-06, documents#03).** `retention_class` is a code validated against configuration `documents.retention.classes` (`422 UNKNOWN_RETENTION_CLASS`), listed by `GET /retention-classes`. [Default] list, from NFR-RET-001, all provisional until counsel confirms (OI-06):

  | Code | Period | Runs from |
  |---|---|---|
  | `CUSTOMER_LOAN_RECORD` | P10Y | RELATIONSHIP_END |
  | `ACCOUNTING_RECORD` | P10Y | FINANCIAL_YEAR_END |
  | `AML_RECORD` | pending (AML Act) | PENDING |
  | `AUDIT_LOG` | P10Y | CREATION |
  | `DFA_DEVICE_LOG` | P2Y | CREATION |

  Still open: which document types map to which class (callers choose the class today); how documents learns that a relationship ended or a financial year closed (an event or call from the owner is needed before the disposal batch, NFR-RET-002, is built); legal hold.
- **Upload limits and types (documents#04).** [Default], configurable: PDF and other non-image types up to 20 MB (20 971 520 bytes); images accepted up to 20 MB and stored at most 1 MB (1 048 576 bytes) after compression; transport cap 21 MB; allowed types PDF, JPEG, PNG, CSV, plain text (e.g. MT940), JSON, NDJSON, XML (e.g. STR), XLSX. Still open: (a) an image that cannot reach 1 MB at acceptable legibility is refused (`422 IMAGE_NOT_COMPRESSIBLE`) as the [Default]; storing at best effort is the alternative; (b) the type list and limits for files that are neither images nor PDFs (statements, return files, audit exports, migration files) need confirmation; (c) documents must raise the smss-chassis `IdempotencyFilter` multipart cap (`DEFAULT_MAX_MULTIPART_BODY_BYTES`, 10 MiB) to the transport cap, or exclude its upload paths from that filter and apply its own key binding (as published).
- **Uploads only through the owning service.** `POST /documents` and `POST /documents/{id}/versions` are for service clients; `owner_service` is the caller's client id. web-workspace and dfa-mobile uploads (e.g. KYC images) go through the owning service's API. Confirm with customer-origination and collections that this suits their device and BFF flows.
- **Read access.** Each document carries `access.read_roles` (users), `access.read_clients` (other services) and `access.restricted` (only those may learn it exists; tipping-off), set by the owner; others get `404 NOT_FOUND` and lists omit the document. The reporting view carries `access_restricted` (not the lists); reporting consumers hide restricted rows from roles that are not entitled, and also keep the `owner_service = 'aml'` filter. documents does not know branch data scope or per-user rules: an owner that needs them (e.g. audit: examiners see only their own exports) keeps `read_roles` empty and streams the content through its own API after its own check, using `GET /documents/{id}/content` with its service token. This answers audit's export-storage expectation (CC-004 open item): audit uploads the export with `POST /documents` and either lists the auditor roles or proxies the download.
- **Usage meters (D-23, documents#06).** Not defined in D-23. [Default] proposal: `documents.stored` (versions stored that day), `documents.storage_bytes` (bytes held at end of day), `documents.rendered` (renders that day); confirm with institution-iam's usage statement.
- **Exceptions raised (D-04).** `DOCUMENT_INFECTED` (malware found on upload), `DOCUMENT_RENDER_FAILED`, `TEMPLATE_DECISION_REJECTED` (a TaskDecided that failed the checks), `SCANNER_SIGNATURES_STALE` (signature mirror older than `documents.scan.max-signature-age`, [Default] 48 hours, which also makes uploads `503 SCANNER_UNAVAILABLE`). Severities and owner roles to be set in documents#04 / #05.
- **Contract test.** The executable contract test (JUnit, validating `events/examples/TemplatePublished.example.json` and the negative variants against the schema with the chassis envelope, following smss-chassis `Contracts.java`) lands in documents#02, because a contract run may not add code under `src/`. For CC-006 the same checks were run with Python `jsonschema` (draft 2020-12) and `./gradlew :services:documents:lintContracts`.
- **Screen map (G8).** List and search endpoints are derived from SPEC.md, the callers and web-workspace#21 (template administration with preview) because web-workspace#01 has not published its screen map; the screen list still needs product-owner sign-off.
