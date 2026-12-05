# 07: Deliver audit_outbox rows to audit POST /audit-records

**Requirements:** None in SPEC.md (D-03)

**What to build:** The relay also captures inserts to each service's audit_outbox table and delivers them to audit's POST /audit-records with the same ordering, retry and dead-letter guarantees as domain events.

**Blocked by:** #04 Per-aggregate ordering, exponential-backoff retries and dead-lettering to exceptions-recon; audit#01 Publish the audit contract: POST /audit-records, audit record schema, search/export and root-hash verification APIs; smss-chassis#09 Audit outbox writer (D-03)

**Status:** ready-for-agent

- [ ] Given a service commits a change with an audit record, then audit receives that record exactly once (redeliveries deduplicated by audit).
- [ ] Audit delivery failures retry and dead-letter like events, without blocking domain-event delivery.
- [ ] Delivered bodies validate against audit#01's schema.
