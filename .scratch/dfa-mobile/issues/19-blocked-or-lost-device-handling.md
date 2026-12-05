# 19: Blocked or lost device: quarantine push, then self-wipe

**Requirements:** FR-DFA-040, FR-DFA-041, FR-DFA-042

**What to build:** When an MFI admin or branch manager blocks a device from the web, the device's token and key are revoked. If the device reconnects, it pushes any signed receipts for quarantine and then wipes itself. Because receipts are numbered by device and sequence, a device that later syncs after its receipts were rebuilt by a supervisor is matched by receipt number and device ID on the server and never posted twice.

**Blocked by:** #10 Cash receipt with gapless number, device signature and printed proof

**Status:** ready-for-agent

- [ ] FR-DFA-040: given the device is blocked, when it next reaches the server, then it pushes all unsynced signed receipts, and after the push is acknowledged it wipes all local data and the Keystore key.
- [ ] FR-DFA-040: a failed push after block keeps retrying the signed receipts only; no other capture is allowed.
- [ ] FR-DFA-041 (client half): nothing on the device changes the receipt sequence or signed receipts, so the server can rebuild from its last sync point and the sequence gap. A test confirms the gapless sequence and signatures survive a block.
- [ ] FR-DFA-042 (client half): receipts pushed after a rebuild carry their original number and device ID unchanged; the device accepts the `duplicate` or `held` result without changing its own receipt.
