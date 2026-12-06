# 20: Route non-collections DFA commands to their owning services

**Requirements:** FR-DFA-020 (extension, G4)

**What to build:** Field officers capture members, groups, consents, applications, signatures and complaints offline. When the device syncs, collections accepts these commands in the same push, forwards each to its owner's published API (customer-origination, compliance-reporting) with the command's Idempotency-Key and the officer's identity, and returns a per-command result. Collections stores only the routing record, never the owner's data.

**Blocked by:** #11 DFA device registry and sync push; compliance-reporting#01 Publish the compliance-reporting contract; customer-origination#01 Publish the customer-origination contract

**Status:** ready-for-agent

- [ ] Given a push with mixed commands, then collections commands are applied locally and others are forwarded; each gets accepted, rejected (with the owner's problem code), conflict or retry_later.
- [ ] Re-sending the same commandId never creates a second record at the owner (same Idempotency-Key).
- [ ] If an owner is unavailable, the command is reported retry_later and the device keeps it; nothing is lost.
- [ ] Routing table is data (commandType -> owner endpoint, schemaVersion) and an unknown commandType is rejected with a stable code.
- [ ] RLS test for the routing table.
