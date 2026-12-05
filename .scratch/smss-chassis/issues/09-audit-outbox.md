# 09: Audit outbox writer (D-03)

**Requirements:** None in SPEC.md (D-03)

**What to build:** A service calls the chassis audit writer in the same transaction as each change, export, sensitive view or configuration change; it writes an audit record (actor, mfi_id, action, entity, before/after values of changed fields, IP or device, timestamp) to the service's audit_outbox table, which cdc-relay delivers to audit. The record matches the audit service's published record schema.

**Blocked by:** #04 Transactional outbox + §18.3 event envelope; #08 Service-to-service client-credentials JWT (outbound client and inbound verification); audit#01 Publish the audit contract: POST /audit-records, audit record schema, search/export and root-hash verification APIs

**Status:** ready-for-agent

- [ ] The audit record and the business change commit or roll back together.
- [ ] Only changed fields are captured in before/after; fields marked sensitive are masked per the masking rules.
- [ ] Actor, IP or device are taken from the request context, not from the client body.
- [ ] Records validate against the audit service's published schema.
- [ ] The audit_outbox table has mfi_id NOT NULL, RLS, FORCE ROW LEVEL SECURITY and an RLS test.
