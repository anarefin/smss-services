# 04: Transactional outbox + §18.3 event envelope

**Requirements:** None in SPEC.md (§17.1 outbox table, §18.3 envelope, D-30)

**What to build:** A service saves its entity and calls the chassis outbox publisher inside the same transaction; the outbox row holds the full §18.3 envelope (event_id, event_type, event_version, mfi_id, source, aggregate_id, aggregate_seq, occurred_at, value_date, correlation_id, payload) ready for Debezium CDC. A migration helper creates the outbox table with the §17.1 columns and RLS.

**Blocked by:** #02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant)

**Status:** ready-for-agent

- [ ] Publishing outside an active transaction is refused.
- [ ] Entity and outbox row commit or roll back together (component test on real PostgreSQL).
- [ ] aggregate_seq increases by one per aggregate with no gaps under concurrent writers.
- [ ] event_id is a time-ordered UUID; mfi_id comes from the tenant context; occurred_at comes from the chassis clock.
- [ ] The outbox table has mfi_id NOT NULL, RLS and FORCE ROW LEVEL SECURITY, with an RLS test.
- [ ] Payload is validated against the producer's published JSON Schema in tests.
- [ ] Decision (proposed, see DECISIONS-PROPOSED.md G6): a chassis scheduled job deletes the service's own outbox rows older than a configured retention (default 7 days) in batches; only the owning service ever deletes them.
