# 01: Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Requirements:** None in SPEC.md (contract only; D-12)

**What to build:** In a services/rule-engine/contracts CC branch, publish the OpenAPI 3.1 file for POST /evaluate (rule keys + facts → decision + rule key and version), the explain read API that screens use to cite the regulation, rule and rule-version administration (draft, submit for approval, list upcoming), MFI tightening, and the JSON Schema for rule.RuleVersionApproved, plus the reporting view. Consumers can then stub the engine.

**Blocked by:** None (can start immediately)

**Status:** done

- [x] OpenAPI under the rule-engine base path covers evaluate, explain, rule/version read and admin, upcoming-rules listing and MFI tightening; every state-changing call requires Idempotency-Key and documents problem+json codes (including RULE_BLOCKED).
  - `POST /evaluate` changes nothing and takes no `Idempotency-Key` (as documents' `:preview`); `POST /events` is the chassis inbox (idempotent by `event_id`). Catalogue in `components.x-problem-codes`, `RULE_BLOCKED` with `rule_key`/`rule_version` (CC-007).
- [x] Evaluate response always carries rule key and version for each rule applied.
  - `RuleResult.rule_key` and `rule_version` are required (plus `tightening_version` when an MFI tightening applied); `blocking_rules` lists the blocking pairs.
- [x] rule.RuleVersionApproved JSON Schema (rule key, version, effective from) published (D-12).
  - Deferred part (developer decision from CC-006): the schema and its example fixture (`contracts/events/examples/RuleVersionApproved.example.json`) are published, pass `lintContracts`, and the example (plus negative variants) was validated with Python `jsonschema` draft 2020-12. The executable JUnit contract test needs code under `src/`, which a contract branch may not touch; it is built in rule-engine#02 against that fixture.
- [x] Reporting view published (D-09).
- [x] CONTRACTS-INDEX row and a CC ledger section with a PENDING line per consumer.
  - CC-007 with 14 PENDING lines (aml, cdc-relay, collections, compliance-reporting, customer-origination, exceptions-recon, finance, institution-iam, loan-servicing, migration-service, notifications, qa-e2e, sector-reports, web-workspace).
- [x] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
  - web-workspace#01 has not published its screen map: the list endpoints (`GET /rules`, `GET /rules/{key}/versions`, `GET /upcoming-rules`, `GET /effective-rules`, `GET /tightenings`) are derived from SPEC, the callers' CONTRACTS.md and web-workspace#21/#22, as in CC-003/CC-006; re-check against the screen map when it is published.
