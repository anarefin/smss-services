# 03: Audit of sensitive-screen views and exports

**Requirements:** D-03

**What to build:** When a user opens a sensitive screen (for example member identity, NIDA data, AML case, support-access session) or exports data, the BFF writes an audit record (actor, action, entity, IP/device) through the smss-chassis audit library. The library puts it in the BFF's audit outbox, and cdc-relay delivers it to the audit service. This is the only data the BFF stores.

**Blocked by:** #02 BFF and SPA skeleton: sign-in, role-aware shell, bilingual formats; audit#01 Publish the audit contract: POST /audit-records, audit record schema, search/export and root-hash verification APIs; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#09 Audit outbox writer (D-03)

**Status:** ready-for-agent

- [ ] The list of sensitive screens and export actions is configuration, not code, and is reviewed with compliance.
- [ ] Opening a sensitive screen or running an export writes one audit record with actor, action, entity, IP and user agent in the same transaction as the outbox row.
- [ ] The BFF's audit outbox table has `mfi_id NOT NULL`, an RLS policy and `FORCE ROW LEVEL SECURITY`; an RLS test shows MFI A's context sees no MFI B rows and a session without a tenant sees zero rows.
- [ ] Component test on real PostgreSQL (Testcontainers) with RLS on.
- [ ] Open question: AGENTS.md says the BFF holds no business data, while D-03 needs a BFF-owned audit outbox schema. Confirm with platform-compose that a `web_workspace` schema is provisioned.
