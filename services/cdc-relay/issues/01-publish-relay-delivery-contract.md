# 01: Publish the cdc-relay contract: event delivery to /events, subscription registry, audit-record delivery and reporting view

**Requirements:** None in SPEC.md (contract only; D-03, D-04, D-09)

**What to build:** In a services/cdc-relay/contracts CC branch, publish what every service relies on from the relay: the POST /events delivery call it makes to subscribers (envelope body, service JWT, correlation and retry headers, the "2xx only after inbox commit" rule and how non-2xx is retried), the subscription registry format that maps event types to consumer services (seeded from CONTRACTS-INDEX), the delivery of audit_outbox rows to audit POST /audit-records, the dead-letter call to exceptions-recon, and the relay's reporting view. The CC lists one PENDING line per consuming service.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI 3.1 describes the subscriber-side POST /events contract the relay calls, including success and retryable responses.
- [ ] The subscription registry format and the initial routing table cover every event in CONTRACTS-INDEX and DECISIONS.md.
- [ ] Audit-record delivery is documented as a pass-through of each audit_outbox row to audit's POST /audit-records (D-03).
- [ ] Dead-letter payload sent to exceptions-recon POST /exceptions is documented (D-04).
- [ ] The relay's reporting view (delivery status, lag per slot) is published and marked backward-compatible (D-09).
- [ ] CONTRACTS-INDEX row and a CC ledger section with one PENDING line per consumer are added in the same branch.
- [ ] Lint passes for all contract files.
