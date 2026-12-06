# 11: Branch day and cashier desk

**Requirements:** UI for FR-INS-030, FR-INS-031, FR-INS-032, FR-INS-033, FR-INS-034, FR-COL-010, FR-COL-014, FR-COL-015, FR-COL-021, FR-COL-022

**What to build:** The branch manager or accountant opens the branch day with counted vault cash and works through close readiness, including exceptions by class. They close the day, or request a provisional close that needs approval, and a finance lead can approve reopening a closed day. At the cashier desk, staff record branch receipts (with reversal under maker-checker), accept officers' cash hand-overs, see custody differences, and work the unidentified-money and suspense queue.

**Blocked by:** #04 Single task inbox with SLA, priority, delegation and decide; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Day open records vault cash counted by two people; close shows the server's readiness checks and blocks with each failing check named.
- [ ] Provisional close and reopen go through the inbox with the required approver roles.
- [ ] Branch receipt entry uses the amount input with thousand separators and an `Idempotency-Key`; reversal is a maker-checker request, never a delete.
- [ ] Hand-over acceptance shows expected and counted amounts; a difference is recorded as the server returns it, never adjusted in the UI.
- [ ] Unidentified money and suspense items can be linked or refunded through the owner's maker-checker.
