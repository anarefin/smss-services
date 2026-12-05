# 09: Row-level replication of published reporting views into the reporting database

**Requirements:** none (FR-SHR-110 feed; D-25 reporting store)

**What to build:** compliance-reporting's projector needs each service's reporting facts. The relay streams row changes for the tables and columns each owner publishes in its reporting-view contract (and only those) from every service database into the reporting PostgreSQL, keeping mfi_id on every row. Owners never expose columns outside their reporting view; the relay never writes into service schemas.

**Blocked by:** #03 Tracer: read one database's WAL and deliver outbox inserts to subscriber /events; compliance-reporting#01 Publish the compliance-reporting contract; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [ ] Given a column not listed in the owner's reporting-view contract, then it never reaches the reporting database.
- [ ] Every replicated row carries mfi_id and lands in an RLS-protected table; an RLS test proves MFI A cannot read MFI B's rows.
- [ ] Inserts, updates and deletes replicate in commit order per table; lag is exposed as a metric with an alert threshold.
- [ ] A reporting-view version bump is applied without data loss (old version kept until the projector moves).
- [ ] A re-snapshot of one owner's view can be run without stopping replication of others.
