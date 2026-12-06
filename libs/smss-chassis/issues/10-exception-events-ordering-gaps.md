# 10: exception.Raised / exception.Resolved publisher and out-of-order event handling

**Requirements:** None in SPEC.md (D-04; §18.3 out-of-order rule)

**What to build:** A service raises and resolves exceptions (type, severity, source service and record, owner role, SLA) through its outbox with one call, and consumes exceptions.StatusChanged for exceptions it raised. The inbox helper holds an event that arrives ahead of a missing aggregate_seq for up to 5 minutes [Default] and then raises an exception instead of blocking.

**Blocked by:** #04 Transactional outbox + §18.3 event envelope; #05 Inbox dedup for the POST /events consumer endpoint

**Status:** done

- [x] Raising and resolving an exception writes exception.Raised / exception.Resolved to the outbox in the caller's transaction, matching the published schema.
- [ ] A helper handles exceptions.StatusChanged for the raising service's own exceptions.
  Provisional: field names exception_id/status are not yet published by exceptions-recon (CHANGE-REQUESTS #4); helper ships as EXPERIMENTAL until exceptions-recon#01 merges.
- [x] An out-of-order event waits up to the configured gap timeout (default 5 minutes, OI-17) and is then sent to the exception queue; later in-order events for other aggregates are not blocked.
- [x] Test with a gap that fills inside the timeout (processed in order) and one that does not (exception raised).
