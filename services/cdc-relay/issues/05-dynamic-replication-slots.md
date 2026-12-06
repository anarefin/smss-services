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

## Comments

- BitsPay comparison, 2026-12-06. These are design notes for the slot lifecycle; cdc-relay's SPEC and D-30 take precedence. BitsPay registers one Debezium connector per database from a template (`deploy/init/connect/register.sh`, `outbox-connector.template.json`):
  - The publication is created by the owning service's Flyway V1 (`CREATE PUBLICATION <pkg>_outbox_pub FOR TABLE outbox_event`), with `publication.autocreate.mode: disabled`.
  - The replication slot is created **before** the service first writes, by the postgres init step, so no outbox row written during startup is missed. For new level 3 MFI databases, create the slot as part of provisioning, before the tenant is activated.
  - If a slot is missing but the outbox table already has rows, it refuses to recreate the slot silently: events would be lost. It fails and tells the operator to reset or replay. Consider raising an exception (exceptions-recon) instead of auto-creating in that case.
  - Configuration is applied with an idempotent create-or-update, followed by polling until the connector and its task report RUNNING, with a timeout and a hard fail on FAILED.
  - `snapshot.mode: no_data`: only changes after the slot exists are streamed.
