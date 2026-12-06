# 14: Lost or stolen device: quarantine, rebuilt receipts and late sync

**Requirements:** FR-DFA-040, FR-DFA-041, FR-DFA-042

**What to build:** When institution-iam blocks a device (D-11), collections immediately stops accepting its pushes as normal work: if the device reconnects, its signed receipts are taken into quarantine and the device is told to wipe. A supervisor rebuilds unsynced receipts from evidence (last sync point, sequence gap, SMS confirmations, borrower copies, cash handed over), each under maker-checker. If the original device later syncs, its receipts are matched to rebuilt ones by receipt number and device ID and never posted twice.

**Blocked by:** #13 DFA receipt integrity: sequence, signature, proof and conflicts; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-DFA-040: on institution.DeviceBlocked the local device is marked blocked; a later push is accepted only for signed receipts, which go to quarantine (held), and the response instructs the device to wipe; no other command is applied.
- [ ] FR-DFA-041: a rebuild view for a device returns last sync point, receipt-sequence gap, SMS confirmations, borrower receipt copies and cash handed over.
- [ ] FR-DFA-041: each rebuilt receipt is recorded with evidence and needs maker-checker approval before it validates and emits PaymentReceived.
- [ ] FR-DFA-042: when the original device syncs, a receipt matching a rebuilt one (receipt number + device ID) is linked and not posted again; any difference creates a supervisor task.
- [ ] State-changing calls require `Idempotency-Key`; tests named after each requirement ID; RLS test for any new table.
