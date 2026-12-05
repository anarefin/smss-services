# 05: Dynamic replication-slot management from the tenant directory with WAL retention alerting

**Requirements:** NFR-ARC-003

**What to build:** The relay keeps exactly one replication slot per database, driven by the institution-iam tenant directory: the level 1 and level 2 databases each have one slot, and every level 3 MFI database adds one when it appears and drops it when it leaves. WAL retention per slot is exported as a metric and alerts above 10 GB [Default]; the number of level 3 databases per relay instance is capped (OI-21, 50 [Default]).

**Blocked by:** #03 Tracer: read one database's WAL and deliver outbox inserts to subscriber /events; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Given a new level 3 MFI in the tenant directory, when the relay refreshes, then a slot is created and its events are delivered.
- [ ] Given an MFI is moved or removed, then its slot is dropped only after its pending events are delivered.
- [ ] Never more than one slot per database.
- [ ] WAL retention per slot is a metric; an alert fires above the configured threshold (default 10 GB).
- [ ] When the level 3 cap (default 50, OI-21) is reached, further level 3 databases are refused for this instance and an exception is raised.
