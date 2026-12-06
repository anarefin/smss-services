# 04: Per-aggregate ordering, exponential-backoff retries and dead-lettering to exceptions-recon

**Requirements:** NFR-ARC-002

**What to build:** Events for one aggregate_id are delivered serially per subscriber while different aggregates go in parallel. A failed delivery is retried with exponential backoff for up to 24 hours, then dead-lettered to exceptions-recon through POST /exceptions without blocking other aggregates.

**Blocked by:** #03 Tracer: read one database's WAL and deliver outbox inserts to subscriber /events; exceptions-recon#01 Publish the exceptions-recon contract

**Status:** ready-for-agent

- [ ] Test NFR-ARC-002 ordering: Given two events for the same aggregate, when the first delivery fails, then the second is not delivered until the first succeeds or dead-letters.
- [ ] Events for other aggregates continue to flow while one aggregate is retrying.
- [ ] Backoff is exponential with a 24-hour ceiling [Default], configurable; retry state survives restart.
- [ ] After the ceiling, the event is dead-lettered by calling exceptions-recon POST /exceptions with an Idempotency-Key, and the aggregate's later events resume (D-04).
- [ ] Metrics show retry count, oldest undelivered age and dead-letters per subscriber.
