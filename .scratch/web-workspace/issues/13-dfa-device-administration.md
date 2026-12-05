# 13: DFA device administration, sync status and receipt rebuild

**Requirements:** UI for FR-DFA-040, FR-DFA-041, FR-DFA-042

**What to build:** An MFI admin generates one-time enrolment codes for officers' devices and sees each device's binding, app version, last sync and unsynced items. An MFI admin or branch manager can block a lost device straight away. For a lost device, the supervisor sees its last sync point, the gap in its receipt sequence, SMS confirmations and cash handed over. They record rebuilt receipts with evidence under maker-checker, and later handle any differences when the original device syncs.

**Blocked by:** #04 Single task inbox with SLA, priority, delegation and decide; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Enrolment-code generation and device block call institution-iam with an `Idempotency-Key`; a blocked device shows as blocked within the server's revocation time.
- [ ] Device list shows binding, model, app version, last sync and pending-sync state.
- [ ] Rebuild screen shows last sync point, sequence gap, SMS confirmations, borrower receipt copies and hand-overs; each rebuilt receipt is a maker-checker request with evidence uploaded through documents.
- [ ] Original-device sync differences and offline receipt conflicts (FR-DFA-033) arrive as supervisor tasks in the inbox showing both versions side by side.
- [ ] Open question: no collections endpoint for receipt rebuild or device gap data is in CONTRACTS-INDEX; a change request is needed (raised in #01).
