# 11: DFA device registry and sync push

**Requirements:** FR-DFA-020, FR-DFA-021

**What to build:** An enrolled DFA device pushes an ordered batch of commands (create member, submit application, record receipt, log contact, hand-over) and gets a per-command result. Collections keeps its own device table (public key, app version, last sync, receipt sequence) fed by institution.DeviceEnrolled / DeviceBlocked (D-11), and applies each command through the owning domain's API (customer-origination for members and applications, collections itself for receipts, contacts and hand-overs). This is the push tracer; pull, signatures and device loss follow.

**Blocked by:** #08 Officer cash custody, limit and hand-over; customer-origination#01 Publish the customer-origination contract; dfa-mobile#01 Publish the DFA consumer contracts (sync, device enrolment, receipt signing payload); institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-DFA-020: push accepts an ordered batch where each command has client UUID (idempotency key), client timestamp, device sequence number, GPS and payload; batches over 200 commands or 5 MB are rejected with a stable problem+json code.
- [ ] FR-DFA-021: each command returns accepted, duplicate (already applied, returning the original result), rejected (with reason code) or held (needs supervisor review); results are stored per command with the batch.
- [ ] Re-pushing a command with a known client UUID returns duplicate with the original result and applies nothing (covers "application submitted twice", §14.7).
- [ ] Commands are applied in device-sequence order; one rejected command does not roll back accepted ones.
- [ ] Device table is filled only from institution.DeviceEnrolled / DeviceBlocked; a push from an unknown device is refused; device last-sync is updated on each push.
- [ ] Member edits pushed from a device that conflict with server identity fields: server values win and the device change becomes a review task (§14.7).
- [ ] RLS tests for device, sync_batch and sync_command tables; cross-MFI isolation test on push; tests named after FR-DFA-020 and FR-DFA-021.
