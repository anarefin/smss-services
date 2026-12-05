# 13: DFA receipt integrity: sequence, signature, proof and conflicts

**Requirements:** FR-DFA-030, FR-DFA-031, FR-DFA-032, FR-DFA-033

**What to build:** Field cash receipts pushed from a device carry device-scoped numbers (device short ID + gapless sequence) and a device signature. Collections verifies the signature against the registered public key, holds receipts with invalid signatures, detects sequence gaps, sends the borrower SMS after sync where no proof was given at capture, and never discards an authenticated offline receipt because the server record differs; conflicts become supervisor tasks.

**Blocked by:** #06 Held receipts, supervisor decision and receipt reversal; #11 DFA device registry and sync push

**Status:** ready-for-agent

- [ ] FR-DFA-030: receipt numbers follow device short ID + sequence; a gap in a device's sequence detected on the server raises `exception.Raised` naming the device and missing numbers.
- [ ] FR-DFA-031: the signature is verified over the canonical payload (receipt number, member, loan, amount, value date-time, GPS, officer) using the public key from DeviceEnrolled; a valid signature validates the receipt; an invalid signature makes it held.
- [ ] FR-DFA-032: Given a receipt captured without printed proof, when the device syncs, then PaymentReceived drives the borrower SMS with the receipt number; the receipt is accepted whether or not printed proof was recorded.
- [ ] FR-DFA-033: an authenticated offline receipt whose loan has since closed or been transferred is accepted as money received (allocation and overpayment left to loan-servicing); any difference against the server record creates a supervisor task showing both versions; no receipt is discarded.
- [ ] A follow-up contact pushed for a loan already paid is accepted as history and the case closes on the server (§14.7).
- [ ] DFA duplicates (same receipt number + device ID) are stored as duplicate and linked.
- [ ] Tests named after each requirement ID; RLS test for any new table.
