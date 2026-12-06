# 01: Publish the audit contract: POST /audit-records, audit record schema, search/export and root-hash verification APIs

**Requirements:** None in SPEC.md (contract only; D-03)

**What to build:** In a services/audit/contracts CC branch, publish the audit record JSON Schema (actor, mfi_id, action, entity, before/after for changed fields, IP or device, occurred_at, source service), the POST /audit-records delivery endpoint called by cdc-relay, the search and export APIs for internal auditors and BoT examiners, a daily root-hash verification read API, and the reporting view. smss-chassis builds its audit writer against this schema.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] Audit record schema lists the action vocabulary: login, failed login, sensitive view, create, update, approval, rejection, export, configuration change, support access, DFA sync.
- [ ] POST /audit-records is documented as relay-only (service JWT) and idempotent by record ID.
- [ ] Search uses cursor pagination and explicit filters; export is a state-changing call with Idempotency-Key.
- [ ] Reporting view published (D-09).
- [ ] CONTRACTS-INDEX row and CC ledger section with PENDING lines for smss-chassis, cdc-relay, institution-iam and web-workspace.
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
