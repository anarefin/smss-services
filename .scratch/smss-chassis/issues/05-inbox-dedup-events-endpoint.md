# 05: Inbox dedup for the POST /events consumer endpoint

**Requirements:** None in SPEC.md (§17.1 inbox, §18.3 consumer rules, D-30)

**What to build:** A service exposes POST /events with a chassis helper that validates the envelope, sets the tenant from the envelope's mfi_id for a relay-authenticated call, records the event_id in the inbox and then calls the service's handler in the same transaction. A redelivered event returns 2xx and does nothing; the endpoint returns 2xx only after the inbox row is committed.

**Blocked by:** #04 Transactional outbox + §18.3 event envelope

**Status:** ready-for-agent

- [ ] A first delivery records (consumer, event_id, processed_at) and runs the handler in one transaction.
- [ ] A redelivery of the same event_id is a no-op that still returns 2xx.
- [ ] A handler failure rolls back the inbox row and returns a non-2xx so the relay retries.
- [ ] Only calls with a service JWT for the relay client are accepted.
- [ ] The inbox table has mfi_id NOT NULL, RLS and FORCE ROW LEVEL SECURITY, with an RLS test.
- [ ] Unknown payload fields are ignored (additive contract changes).
