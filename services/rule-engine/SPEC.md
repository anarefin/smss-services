# rule-engine – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Dated, versioned regulatory parameters by jurisdiction and provider type, maker-checker activation, evaluate API (p95 < 50 ms), explain API, seeded with the §4.2 Mainland rule set.

---

### 4.1 Rule engine requirements

- **FR-SHR-010** Each rule shall hold: key, jurisdiction, provider
  types, value or table, unit, source citation, effective from/to,
  approval reference, created by, approved by.

- **FR-SHR-011** A rule version takes effect only after maker-checker
  approval by two SSE compliance administrators. MFIs may set stricter
  values where the rule is marked mfi_may_tighten, never looser.

- **FR-SHR-012** Every decision that applies a rule (eligibility, fee
  check, classification, provision, recovery lock) shall record the rule
  key and version used.

- **FR-SHR-013** The rule engine shall expose a synchronous evaluate API
  (p95 under 50 ms) and a read API for screens that explain a block to
  the user, citing the regulation.

- **FR-SHR-014** A future-dated rule shall be visible to MFIs from the
  day it is approved, with a countdown banner to the effective date.

### 17.2 Entities by schema (extract: rows for this package)

| Schema (service) | Entity                                                                | Key columns                                                                                                                                       |
|------------------|-----------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------|
| platform         | rule, rule_version                                                    | key, jurisdiction, provider_types\[\], value jsonb, effective_from/to, source, approval_ref                                                       |
