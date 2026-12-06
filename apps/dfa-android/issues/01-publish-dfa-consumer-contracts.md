# 01: Publish the DFA consumer contracts (sync, device enrolment, receipt signing payload)

**Requirements:** — (contract publication; dfa-mobile provides no API or event of its own, so this publishes what it consumes)

**What to build:** dfa-mobile exposes nothing in §18.2/§18.4, so its contract is the consumer side: consumer-driven contract expectations against collections' sync push and pull and against institution-iam's device enrolment and registration, plus the device-bound Keycloak flow it relies on. These are published under the dfa-mobile contracts area through a `contracts/dfa-mobile/CC-NNN-...` branch so collections and institution-iam can verify against them in CI before either side writes code. Any command, field or result code the device needs that the providers have not published is raised as a change request, not invented.

**Blocked by:** collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Consumer contract for collections sync push covers: ordered command batch, per-command client UUID (idempotency key), client timestamp, device sequence number, GPS and payload; batch limits of 200 commands or 5 MB; per-command results accepted / duplicate (with original result) / rejected (with reason code) / held.
- [ ] Consumer contract for collections sync pull covers: per-entity change cursors, delta sets with tombstones, the cursor-expired response that forces full resync, and the minimum-app-version rejection used by FR-DFA-005.
- [ ] Consumer contract for institution-iam device registration (enrolment code, public key, device ID, model, OS version, app version) and its error codes.
- [ ] The canonical receipt payload that the device signs (receipt number, member, loan, amount, value date-time, GPS, officer) is written down field-by-field with its byte-level canonical form and agreed with collections, which verifies it.
- [ ] Every state-changing call in the contracts carries an `Idempotency-Key`; every error response is RFC 9457 problem+json with a stable code the app can map to a localised message.
- [ ] Contracts merged to `main` via the CC branch flow with a `### CC-NNN` ledger section listing collections and institution-iam as verifying providers (`PENDING`).
- [ ] All offline commands use the collections sync envelope; the command catalogue (owner per commandType) is agreed with collections#01 (G4).
- [ ] Open question: the §14.3 online-only functions (NIDA verify, CRB enquiry, branch-manager approval, mobile money push request) have no call path in this package's CONTRACTS.md, which lists only collections sync and Keycloak. Raise a change request asking whether they go through sync or direct domain APIs through APISIX.
