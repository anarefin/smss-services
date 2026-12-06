# 03: Tracer: read one database's WAL and deliver outbox inserts to subscriber /events

**Requirements:** NFR-ARC-001

**What to build:** The relay reads one service database's WAL through a logical replication slot with the embedded Debezium engine, maps each outbox insert to the §18.3 envelope, looks up subscribers in the registry and calls each subscriber's POST /events. A delivery counts only on 2xx, which subscribers return only after recording the event in their inbox.

**Blocked by:** #02 Relay skeleton: boots on smss-chassis with its own schema, health and Compose service; smss-chassis#04 Transactional outbox + §18.3 event envelope; smss-chassis#05 Inbox dedup for the POST /events consumer endpoint

**Status:** ready-for-agent

- [ ] Test NFR-ARC-001: Given a service writes a state change and an outbox row in one transaction, when the transaction commits, then the relay delivers the envelope to every subscriber's /events endpoint.
- [ ] A rolled-back transaction produces no delivery.
- [ ] The envelope delivered is byte-for-byte the outbox payload plus envelope fields; no field is renamed (D-30).
- [ ] Relay position is persisted so a restart neither loses nor skips events; redeliveries after restart are tolerated by subscriber inbox dedup.
- [ ] Delivery uses a service JWT.
