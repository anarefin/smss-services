# 12: Running custody, hand-over to cashier and bank deposit

**Requirements:** §14.3 Custody module (no requirement ID)

**What to build:** The officer always sees the running custody total from field receipts. They can record a hand-over to the branch cashier or a bank deposit with a photo of the slip. Both are queued as signed commands and clear custody once the server accepts them. As the custody limit gets close, the app warns, and above it new cash receipts are blocked until a hand-over is recorded (collections FR-COL-023).

**Blocked by:** #07 Background sync over weak networks with resumable photo upload; #10 Cash receipt with gapless number, device signature and printed proof

**Status:** ready-for-agent

- [ ] Custody total = sum of accepted and pending field cash receipts minus accepted hand-overs and deposits; shown on Home and the custody screen at all times.
- [ ] Hand-over to cashier and bank deposit (with slip photo, uploaded in chunks) are queued as commands with client UUID; custody shows them as pending until accepted.
- [ ] Warning at 80% of the custody limit and block of new cash receipts above it. Limit and warning threshold come from the rule snapshot (default TZS 2,000,000 [Default]; rule key and version recorded), with a rule-citing block message.
- [ ] A rejected hand-over puts the amount back in custody and shows the reason.
