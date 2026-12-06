# 06: Outbox cleanup after delivery and 10-year event archive with replay

**Requirements:** NFR-ARC-004

**What to build:** Once an outbox row has been delivered to all subscribers and 7 days have passed, the relay removes it; every event is archived to MinIO object storage for 10 years (OI-06) so it can be replayed to a subscriber or retrieved for audit.

**Blocked by:** #03 Tracer: read one database's WAL and deliver outbox inserts to subscriber /events; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [ ] Rows are removed only when every subscriber has acknowledged and 7 days [Default] have passed; undelivered rows are never removed.
- [ ] Every event is archived per MFI and day before cleanup; archive retention is 10 years [Default] (OI-06), configurable.
- [ ] An operator can replay archived events for one MFI, subscriber and time range; subscriber inbox dedup makes replay safe.
- [ ] Cleanup and replay are audited.
- [ ] The relay never deletes from service schemas; each service's chassis retention job removes delivered outbox rows (G6). The 10-year archive is written from the event stream.
