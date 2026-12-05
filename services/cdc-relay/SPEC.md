# cdc-relay – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Debezium embedded engine reading each database's WAL, mapping outbox inserts to events, delivering to subscriber /events endpoints with per-aggregate ordering, retries and dead-lettering.

---

### 21.3 Event delivery design

- **NFR-ARC-001** A service writes its state change and an outbox row in
  one transaction. The relay reads the WAL through a logical replication
  slot, maps outbox inserts to events and calls each subscriber's
  /events endpoint. Subscribers return 2xx only after recording the
  event in their inbox.

- **NFR-ARC-002** Per-aggregate ordering: the relay delivers events for
  one aggregate_id serially; different aggregates in parallel. Failed
  delivery retries with exponential backoff up to 24 hours, then
  dead-letters to the exception queue without blocking other aggregates.

- **NFR-ARC-003** One replication slot per database. Level 1 and Level 2
  clusters need one slot each; every Level 3 MFI adds one. The relay
  must manage slots dynamically from the tenant directory, and
  monitoring must alert on WAL retention growth above 10 GB per slot
  **\[Default\]**. Level 3 count is capped per relay instance (OI-21).

- **NFR-ARC-004** Outbox rows are deleted after delivery to all
  subscribers plus 7 days; events are archived to object storage for 10
  years (OI-06) for replay and audit.
