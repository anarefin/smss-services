# 03: Dated, versioned rule store seeded with the §4.2 Mainland rule set

**Requirements:** FR-SHR-010

**What to build:** Rules and rule versions are stored with key, jurisdiction, provider types, value or table, unit, source citation, effective from/to, approval reference, created by and approved by. The full §4.2 Mainland Tier 2 rule set is loaded as data with citations, and a Zanzibar copy is loaded with the Mainland values flagged pending_confirmation (OI-02). SSE users can read rules and their versions.

**Blocked by:** #02 Rule-engine skeleton: boots on smss-chassis with schema, outbox/inbox and health in Compose

**Status:** ready-for-agent

- [ ] Test FR-SHR-010: every stored rule version has all ten fields; a version missing any is rejected.
- [ ] Every §4.2 rule (BR-MEM, BR-ORG, BR-LSV, BR-COL, BR-FIN, BR-CMP, BR-INS) is seeded for TZ-MAINLAND with its source citation.
- [ ] TZ-ZANZIBAR rules are seeded as copies flagged pending_confirmation, visible in read responses.
- [ ] Versions of one rule never overlap in effective period for the same jurisdiction and provider type.
- [ ] Rule tables follow FR-PLT-014 (platform reference data readable by all tenants, writable only by SSE).
- [ ] Platform rule tables are registered global tables (G1); MFI tightening rows are tenant-scoped with mfi_id + RLS.
