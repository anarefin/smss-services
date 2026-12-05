# 10: Cash receipt with gapless number, device signature and printed proof

**Requirements:** FR-DFA-030, FR-DFA-031, FR-DFA-032

**What to build:** For a known member and loan, the officer captures a cash receipt with the amount keypad. The app gives it the next gapless receipt number in the form `<device_short_id>-<seq>`, signs the canonical payload with the device private key and queues a record-receipt command. The borrower gets proof straight away: a printed 58 mm ESC/POS receipt, or, when no printer is available, the officer writes the receipt number in the passbook and the server sends an SMS after sync.

**Blocked by:** #05 Sync tracer: push commands, then pull deltas; #06 Officer portfolio on device, centre purge and Home screen

**Status:** ready-for-agent

- [ ] FR-DFA-030: receipt numbers are `<device_short_id>-<seq>` with seq a gapless counter in the encrypted store; numbering and saving the receipt happen in one local transaction, so a crash never leaves a gap or a duplicate.
- [ ] FR-DFA-031: each receipt is signed with the Keystore private key over the canonical payload agreed in #01 (receipt number, member, loan, amount, value date-time, GPS, officer); the collections contract test verifies the signature with the registered public key.
- [ ] FR-DFA-031: the value date-time is the capture time on the device and is never changed by later sync.
- [ ] FR-DFA-032: with a paired Bluetooth printer, a receipt prints with number, member, loan, amount in TZS with thousand separators, date DD/MM/YYYY and officer.
- [ ] FR-DFA-032: without a printer, the app tells the officer to write the receipt number in the passbook and marks the receipt for a server SMS on sync.
- [ ] The receipt command carries its client UUID as idempotency key; pushing it twice gives `duplicate` with the original result.
- [ ] The custody total on Home increases by the receipt amount.
