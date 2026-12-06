# 03: Exception register: raise, list, assign, resolve

**Requirements:** FR-SHR-080

**What to build:** One exception model for all services. Exceptions arrive three ways and land in a single tenant-scoped register: `exception.Raised` events from any service's outbox, synchronous `POST /exceptions` from cdc-relay for dead-lettered events, and `collections.CustodyDifference`. Users list and filter them with live ageing against their SLA, assign an owner, and resolve with a resolution and approver. Each change publishes `exceptions.StatusChanged`, and `exception.Resolved` from the raising service closes the matching exception. Nothing is dropped.

**Blocked by:** #02 Service skeleton on smss-chassis; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] Flyway creates the exception table(s) with every FR-SHR-080 attribute (type, severity critical/financial/operational, MFI, branch, source service and record, owner, created, SLA due, status, resolution, approver); each new table has `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-SHR-080: Given an `exception.Raised` event, when it is delivered (including redelivery), then exactly one exception exists for that event_id
- [ ] FR-SHR-080: Given cdc-relay posts a dead-lettered event to POST /exceptions with an Idempotency-Key, when the same key is replayed, then no duplicate is created and the original response is returned
- [ ] FR-SHR-080: Given a malformed or unknown-type raise, when received, then it is still stored (as an operational exception of an "unclassified" type) rather than rejected or dropped
- [ ] FR-SHR-080: Given a `collections.CustodyDifference` event, when consumed, then a financial exception is raised against that officer and amount
- [ ] SLA per exception type comes from the rule engine (`POST /evaluate`); the rule key and version are stored on the exception; nothing is hard-coded
- [ ] Ageing is computed from created time; list filter supports SLA-breached
- [ ] Assign and resolve are state-changing POSTs requiring `Idempotency-Key`; invalid transitions (e.g. resolving a resolved exception) return problem+json with a stable code
- [ ] Resolve records resolution and approver; the approver cannot be the same user as the resolver where the type requires approval (maker-checker)
- [ ] Every status change saves the exception and the `exceptions.StatusChanged` outbox row in the same transaction, with an audit record via audit_outbox
- [ ] An `exception.Resolved` from the raising service resolves the matching exception and emits StatusChanged
- [ ] Cross-MFI isolation: a user of MFI A can neither list nor act on MFI B's exceptions
- [ ] Tests named after FR-SHR-080; ≥90 % line coverage on the service package
- [ ] Open question: collections may also raise `exception.Raised` for the same custody difference; confirm whether exceptions-recon should create one from `collections.CustodyDifference` or rely on collections raising it (risk of duplicates)
- [ ] Open question: which exception types require an approver on resolution (SPEC lists "approver" but not when it is mandatory)
