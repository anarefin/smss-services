# rule-engine – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| POST /evaluate (rule keys + facts → decision + rule versions) | Rules |

Base path: `/api/rule-engine/v1/...`. The SRS lists **key** endpoints only; the endpoints derived from SPEC.md, the decisions and the callers' needs are published in `services/rule-engine/contracts/openapi.yaml` (CC-007).

## Published contract files (CC-007)

| File | Content |
|---|---|
| `contracts/openapi.yaml` | OpenAPI 3.1, base path `/api/rule-engine/v1`, every endpoint below; problem-code catalogue in `components.x-problem-codes` (`source: chassis` marks chassis codes, incl. `RULE_BLOCKED`), per-operation codes in `x-problem-codes`; model, tenancy, roles, maker-checker, tightening and evaluate semantics in `info.description` |
| `contracts/events/RuleVersionApproved.json` | JSON Schema 2020-12 of `rule.RuleVersionApproved` version 1 in the §18.3 envelope (`smss-chassis/events/EventEnvelope.json`), with its own enum definitions |
| `contracts/events/examples/RuleVersionApproved.example.json` | The only example, the contract-test fixture: it must validate against the schema (with the chassis envelope) and the negative variants (fractional JSON number as value, missing rule key / version / effective from, other event type, null `value_date`) must not |
| `contracts/reporting-view.yaml` | Stable column list of the `rule_engine` tables for the reporting projector (D-09), `view_version: 1`: G1 global `rule`, `rule_version` (approved only) and tenant `mfi_tightening` |

### Endpoints (CC-007)

All under `/api/rule-engine/v1`. Every state-changing POST and PATCH requires `Idempotency-Key`; `POST /evaluate` (read-like: stores and changes nothing, only the in-memory D-23 counter) and `POST /events` (chassis inbox, idempotent by `event_id`) take none. Every call that changes an existing rule version (`PATCH`, `:submit`, `:discard`) needs `If-Match` (`row_version` / `ETag`; `428 IF_MATCH_REQUIRED`, `412 VERSION_CONFLICT`). No DELETE; a submitted version is never changed, a correction is a new version. Errors are RFC 9457 problem+json with stable codes; lists are cursor-paginated (`?limit&cursor`, max 500, `{items, next_cursor}`). Tenant from the token's `mfi_id` only; no request schema has `mfi_id`, and a body that sends one is refused with `400 MFI_ID_NOT_ACCEPTED`. Platform rules and versions live in smss-chassis G1 global tables (no `mfi_id`, readable by every tenant, FR-PLT-014); MFI tightenings are tenant-scoped. For an MFI token the MFI's jurisdiction and provider type come from the institution-iam tenant directory; platform-level tokens name them on evaluate. Values follow `value_type`: rates and ratios as Decimal strings, money as Money strings with exactly two decimals (`^-?[0-9]{1,16}\.[0-9]{2}$`, NUMERIC(18,2)), never JSON numbers. `rule_key` + `rule_version` (integer, gapless per key across jurisdictions) identifies one version and is what callers record (FR-SHR-012).

| Method and path | Purpose | Callers |
|---|---|---|
| `POST /evaluate` | Rule keys + facts (+ `as_of`) → `decision` ALLOW/BLOCK and, per key, `rule_key`, `rule_version`, value, unit, `value_origin` (PLATFORM / MFI_TIGHTENING, with `tightening_version`), outcome VALUE/PASS/BLOCK with `reason_code`, `lookup_result` for band tables, citation, `pending_confirmation`; p95 < 50 ms from a cache; a BLOCK is a 200, callers return `422 RULE_BLOCKED` from their own APIs (FR-SHR-012, FR-SHR-013) | business and platform services (client credentials) |
| `GET /rules?q&category&jurisdiction&provider_type&enforced_by&mfi_may_tighten&has_upcoming`, `GET /rules/{key}` | Rule catalogue with the version in force and the next approved one (G8) | web-workspace (any user), services |
| `GET /rules/{key}/versions?jurisdiction&provider_type&status&effective_on`, `GET /rules/{key}/versions/{v}` | Version history and one version with the FR-SHR-010 fields; non-approved versions only for SSE compliance administrators | same |
| `GET /rules/{key}/versions/{v}/explanation?tightening_version=` | Explain API: title, statement, block message, value as displayed, unit, source citation, pending-confirmation notice, per `Accept-Language` (en/sw); also for ended versions (FR-SHR-013) | web-workspace, services |
| `GET /upcoming-rules?jurisdiction&provider_type&rule_key&within_days` | Approved future-dated versions (and the MFI's approved future tightenings) with `days_remaining` on the chassis clock, visible from approval (FR-SHR-014 countdown) | web-workspace, services |
| `GET /effective-rules?rule_key&category&enforced_by&as_of` | The values the token's MFI is evaluated under, with the next scheduled change (web-workspace#21; collections bootstrap for dfa-sync, D-12) | web-workspace, collections, services (MFI tokens) |
| `POST /rules` | Define a rule key (no effect until a version is approved) | sse-compliance-admin |
| `POST /rules/{key}/versions`, `PATCH /rules/{key}/versions/{v}`, `POST /rules/{key}/versions/{v}:submit`, `POST /rules/{key}/versions/{v}:discard` | Draft, change a draft, submit for maker-checker approval through an institution-iam task (type `rule-engine.rule-version.activate`), discard (FR-SHR-010, FR-SHR-011, D-24). PATCH, submit and discard only by the version's maker (`created_by`, else `403 RULE_VERSION_MAKER_ONLY`), with `If-Match`; `submitted_by` = `created_by` | sse-compliance-admin (the maker) |
| `POST /tightenings`, `GET /tightenings?rule_key&status`, `GET /tightenings/{id}` | MFI tightening: stricter value (or revert to platform) for a rule version marked `mfi_may_tighten`, in its `tighten.direction`; looser / not tightenable → `422 RULE_BLOCKED`; approved by a second, different mfi-admin through an institution-iam MFI task (type `rule-engine.tightening.activate`); no draft, the requester is the maker; `409 MFI_SUSPENDED` / `MFI_READ_ONLY` from the chassis MFI status guard (FR-SHR-011) | mfi-admin; MFI readers |
| `POST /events` | Chassis inbox: `institution.TaskDecided` (own tasks), `exceptions.StatusChanged` | cdc-relay |

Why the endpoints beyond the ticket's list exist:

- `POST /rules` — the [Default] parameters other tickets read "from the rule engine" (exceptions-recon#03, migration-service#05/#07/#10, sector-reports#03/#04/#05, web-workspace#22) need keys that §4.2 does not list; rule-engine#03 / #05 define them through this call instead of a migration per key.
- `:discard` — a draft or returned version must be closable without deleting it (no DELETE; versions are kept for audit, D-03); rule-engine#05.
- `revert_to_platform` on `POST /tightenings`, and status `LAPSED` — FR-SHR-011 lets an MFI tighten; it must also be able to drop its tightening under the same maker-checker, and a tightening that a new platform version makes looser must stop applying ("never looser"); rule-engine#05.
- `GET /effective-rules` — D-12: dfa-sync serves pull only from its own tables, filled from events, and an MFI onboarded after an approval has no event history; collections needs one read to bootstrap; also the MFI rule list of web-workspace#21.

## Events this package publishes

None in the §18.4 catalogue. From the decisions: `rule.RuleVersionApproved` (D-12, schema `contracts/events/RuleVersionApproved.json`, CC-007) and the chassis events below.

## Events this package consumes

None in the §18.4 catalogue. From the decisions: `institution.TaskDecided` (D-24) for tasks whose `source_service` is rule-engine, and `exceptions.StatusChanged` (D-04).

## Synchronous dependencies (calls out)

- institution-iam `POST /tasks` (rule-version and tightening approval tasks, D-24) and the tenant directory (`GET /tenant-directory`, `GET /tenant-directory/{mfiId}`: jurisdiction profile and provider type of each MFI, cached; MFI list for the event fan-out).

## Contract additions from DECISIONS.md (binding)


### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| rule.RuleVersionApproved | collections | rule key, version, effective from | D-12 |
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| institution.TaskDecided | institution-iam | task, business key, decision, approver, comment | D-24 |
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/rule-engine/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.

## Open items (CC-007)

Every **[Default]** below is a configuration parameter or seed data of rule-engine, not a hard-coded value; a later decision changes data, not code.

- **Maker-checker (decided by the developer, CC-007: FR-SHR-011 = maker plus one different checker; rule-engine#05).** Rule versions: the maker is the version's `created_by`, an SSE compliance administrator (token without `mfi_id`); only the maker may PATCH, `:submit` or `:discard` it (`403 RULE_VERSION_MAKER_ONLY`) and `submitted_by` always equals `created_by`; the checker is one different SSE compliance administrator. Tightenings: no draft; the requesting `mfi-admin` is maker and submitter, the checker a second, different `mfi-admin` (SHARED-CORE §3.2 "parameters within platform limits … A by second admin"). rule-engine raises `POST /tasks` on behalf of the maker: type `rule-engine.rule-version.activate`, business key `rule-engine:rule-version:<rule_version_id>:<submission_no>` (a resubmission after RETURNED is a new task, because institution-iam returns the existing task for a known business key), or type `rule-engine.tightening.activate`, business key `rule-engine:tightening:<tightening_id>`; the decision arrives as `institution.TaskDecided` (rule-engine is already in its consumer list). `approved_by` is an array only so the record keeps its shape.
  - **Checks before acting on `institution.TaskDecided` (security).** rule-engine acts only if (1) the envelope `mfi_id` is the tightening's tenant, or, for a rule version, the task was raised as a platform task; (2) the payload `task_id` equals the stored `approval_ref`; (3) the record is `PENDING_APPROVAL`; (4) neither the approver nor any `on_behalf_of` is the record's `created_by` (FR-SHR-001); (5) its own guard still holds (no overlapping approved version; a tightening is still stricter than the platform value in force). Otherwise it ignores the event (the inbox row still commits) and raises `exception.Raised` `RULE_DECISION_REJECTED`.
  - **Dependency on institution-iam, not yet in its contract (CC-003).** A contract run may not add rows to `contracts/CHANGE-REQUESTS.md`, so rule-engine#05 must raise this change request to institution-iam before it is built:
    1. The SSE compliance administrator role `sse-compliance-admin` (decided by the developer, CC-007; MFA, FR-SHR-003). CC-003 knows only `sse-operator`; institution-iam is asked to add this role.
    2. Task types `rule-engine.rule-version.activate` (platform, permission held by `sse-compliance-admin`) and `rule-engine.tightening.activate` (MFI, [Default] permission held by a second `mfi-admin`) registered for `source_service` rule-engine.
    3. Platform-level tasks raised for a user without `mfi_id`, with a platform checker who is never the maker; CC-003 does not say whether platform tasks exist or which envelope `mfi_id` their `TaskDecided` carries (same open point as documents CC-006).
    4. rule-engine as a trusted service client for the on-behalf-of user claim.
- **Provider types (open, blocks seeding by provider type).** The rule set keys values by provider type (SHARED-CORE §2.1: credit company, financial organisation, housing microfinance company, individual money lender, digital microfinance lender; e.g. BR-LSV-008 housing, BR-LSV-010 / reg. 17 individual money lenders), but institution-iam's published `ProviderType` is `microfinance_company`, `saccos`, `community_microfinance_group`, `individual_money_lender`, `financial_ngo`, `other`. This contract takes provider type codes from the MFI record in institution-iam (`^[a-z][a-z0-9_]*$`, or `*` for all) and does not define its own list. rule-engine#03 must raise a change request to institution-iam to align `ProviderType` with §2.1 before it seeds provider-specific versions.
- **Jurisdiction codes.** Rule-engine uses `TZ-MAINLAND` / `TZ-ZANZIBAR` (SHARED-CORE §4); institution-iam's `jurisdiction_profile` uses `tz-mainland` / `tz-zanzibar` and its holiday calendar `mainland` / `zanzibar`. rule-engine maps the profile by upper-casing; confirm with institution-iam that the profile values are a closed list.
- **Rule keys and tightening ([Default] pending counsel, developer decision CC-007; rule-engine#03).** Keys are the §4.2 rule IDs; a row holding several parameters uses sub-keys `<row id>.<PARAM>` (e.g. `BR-INS-005.ROTATION_MAX_YEARS`, `BR-INS-005.VACANCY_MAX_DAYS`); the published catalogue is `GET /rules`. §4.2 does not say which rules are `mfi_may_tighten`. [Default] proposal, to be confirmed with counsel (OI-01) when rule-engine#03 seeds the data:

  | Tightenable ([Default]) | Direction |
  |---|---|
  | BR-ORG-002 (mandatory application fields) | SUPERSET_IS_STRICTER |
  | BR-ORG-006 (refusal notice within 7 days) | LOWER_IS_STRICTER |
  | BR-LSV-007 (provision rates) | HIGHER_IS_STRICTER, column `rate` |
  | BR-LSV-013 (collateral release within 30 days) | LOWER_IS_STRICTER |
  | BR-COL-001 (14 days' notice before recovery) | HIGHER_IS_STRICTER |
  | BR-FIN-003 (capital restoration plan within 30 days), BR-CMP-002, BR-CMP-005, BR-CMP-006, BR-CMP-007 (response and publication deadlines) | LOWER_IS_STRICTER |
  | BR-FIN-004 (minimum liquid assets 5 %) | HIGHER_IS_STRICTER |
  | BR-INS-002 (lending policy review at least every 3 years), BR-INS-004 (sole proprietor alert thresholds), BR-INS-005 (auditor rotation, vacancy) | LOWER_IS_STRICTER |

  Every other §4.2 rule is not tightenable, including the classification bands BR-LSV-006 / BR-LSV-008 (open: an MFI may want to classify earlier; that needs a band-table tightening rule) and BR-FIN-002 minimum capital (a higher amount set by BoT for one MFI is recorded by institution-iam, `minimum_capital_override_letter_ref`, not by MFI tightening).
- **Keys outside §4.2.** Other tickets read [Default] parameters "from the rule engine" (e.g. exceptions-recon SLA and close-blocking per exception type; migration-service materiality, hypercare length, replay rounding unit and tolerance; sector-reports group and cell thresholds and age band; support-access maximum 72 hours; finance match threshold and tax rates; collections working-day calendar; smss-loan-math inputs). They are ordinary rules: an SSE compliance administrator defines them with `POST /rules` and approves a first version. Their key names are not fixed by this contract; a consumer that needs a key raises a change request to rule-engine, and rule-engine#03 seeds the keys that the tickets name, as [Default] values with `pending_confirmation` where unconfirmed.
- **Money and decimals.** Values follow `value_type`: DECIMAL (rates, ratios, percentages) as Decimal strings, MONEY as Money strings with exactly two decimals (`^-?[0-9]{1,16}\.[0-9]{2}$`, smss-chassis Money / NUMERIC(18,2); CC-001 publishes no OpenAPI component, so the pattern is defined here and in the event schema). `ValueMatchesType` ties `value` / `platform_value` / `effective_value` to `value_type` in responses and the event; requests are checked by the service (`422 RULE_VALUE_INVALID`).
- **MFI status guard (G3, smss-chassis#17).** `POST /tightenings` returns `409 MFI_SUSPENDED` or `409 MFI_READ_ONLY` (codes defined by institution-iam CC-003 and emitted by the chassis guard, which is not yet in CC-001). [Default]: a suspended MFI cannot change parameters. `POSTING_NOT_ALLOWED` does not apply: rule-engine makes no postings. Platform administration and evaluate are not guarded (no MFI write; evaluate is read-like).
- **Rule version type.** `rule_version` is an integer (as in the chassis `RULE_BLOCKED` problem and institution-iam's `RuleRef`); smss-loan-math's `RuleValue.ruleVersion` is a `String`, so callers pass `String.valueOf(rule_version)`. A tightened value is recorded as `rule_key` + `rule_version` + `tightening_version`.
- **Evaluate semantics ([Default], rule-engine#04).** Facts are optional: without the fact a version checks, evaluate returns the value (`VALUE`) and the caller applies it; with it, `PASS` / `BLOCK` with a `reason_code`. At most 50 keys per call. `as_of` defaults to today's business date on the chassis clock; callers pass the value date where the decision is value-dated. Evaluate is not stored by rule-engine; the caller records the rule key and version. rule-engine#04 must exempt `POST /evaluate` from the chassis `IdempotencyFilter` (its `applies` predicate) and keep it free of synchronous calls (tenant-directory data cached).
- **Effective dates ([Default]).** `effective_from` inclusive, `effective_to` exclusive; approving a later version ends the earlier overlapping one at the new `effective_from`. Never back-dated and never moved: submission needs `effective_from` ≥ today; an approval processed after the record's `effective_from` does not activate it ([Default]): the version (or tightening) becomes `RETURNED` with `return_reason` `EFFECTIVE_DATE_PASSED`, rule-engine raises `exception.Raised` `RULE_DECISION_REJECTED`, and the maker re-dates and resubmits the version (a tightening is requested again). institution-iam then shows the task as approved while rule-engine shows the record as returned; the exception tells the SSE or MFI owner role. An approved tightening carries over to a new platform version while it is still stricter; otherwise it lapses (`LAPSED`, audit, `exception.Raised` `RULE_TIGHTENING_LAPSED` for the MFI).
- **RuleVersionApproved per MFI (decision for review, CC-007; D-12).** The event means "the rule value this MFI is evaluated under changes from `effective_from`" and is always emitted under the affected MFI's `mfi_id` (never a platform pseudo-tenant), so consumers stay inside RLS: a tightening gives one event; a platform version is fanned out to one event per MFI whose jurisdiction and provider type it covers (MFI list from the institution-iam tenant directory, exited MFIs excluded). It is emitted at approval, also for future-dated versions (FR-SHR-014). `aggregate_id` is the `rule_key`, so `aggregate_seq` orders changes per MFI and rule; `value_date` is `effective_from`. An MFI onboarded later receives no past events; collections loads its rules with `GET /effective-rules`.
- **Seeded rule set (OI-01, OI-02; rule-engine#03).** The §4.2 Mainland versions are seeded with `approval_ref` `seed:<migration>`, `created_by` / `approved_by` the SYSTEM actor `rule-engine-seed`; Mainland values are subject to counsel sign-off before go-live (OI-01). Zanzibar versions are seeded as copies with `pending_confirmation: true` (OI-02), shown by evaluate, explain, upcoming and effective-rules responses and in the event.
- **Explain texts.** Each version carries English and Kiswahili `title`, `statement` and `block_message` (NFR-USE-001); the explain API picks the language from `Accept-Language`. The Kiswahili texts of the seeded rule set have to be written for rule-engine#03.
- **Usage meter (D-23, rule-engine#04).** Not defined in D-23. [Default] proposal: `rule-engine.evaluations` (evaluate calls per MFI per day; platform-level calls without `mfi_id` are not metered); confirm with institution-iam's usage statement.
- **Exceptions raised (D-04).** `RULE_DECISION_REJECTED` (a TaskDecided that failed the checks), `RULE_TIGHTENING_LAPSED` (a tightening that no longer is stricter than a new platform version). Severities and owner roles to be set in rule-engine#05.
- **Contract test.** The executable contract test (JUnit, validating `events/examples/RuleVersionApproved.example.json` and the negative variants against the schema with the chassis envelope, following smss-chassis `Contracts.java`) lands in rule-engine#02, because a contract run may not add code under `src/`. For CC-007 the same checks were run with Python `jsonschema` (draft 2020-12), `./gradlew :services:rule-engine:lintContracts` and `@redocly/cli lint`.
- **Screen map (G8).** List and search endpoints are derived from SPEC.md, the callers and web-workspace#21 (rule list for the MFI, future-dated versions, maker-checker of new versions within platform limits) and #22 (support-access maximum from the rule engine) because web-workspace#01 has not published its screen map; the screen list still needs product-owner sign-off. G1 and G8 are proposals (`.scratch/DECISIONS-PROPOSED.md`), not DECISIONS.md entries.
