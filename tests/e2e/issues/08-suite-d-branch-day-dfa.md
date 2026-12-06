# 08: Suite D – branch day and DFA: reassignment, lost device, sync conflict, cash shortage, provisional close

**Requirements:** §24.2 Suite D (E1–E5)

**What to build:** Scenarios showing an officer reassigned with pending receipts (E1); a lost device blocked and rebuilt, with the original syncing later without double posting (E2); a sync conflict kept for the supervisor (E3); a cash shortage (E4); and a provisional close with an independent approver that blocks month-end when the issue is critical (E5). DFA traffic is driven through the dfa-sync API.

**Blocked by:** #01 End-to-end harness: bring up the Compose stack, seed MFIs, drive provider-sim and simulated time; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); exceptions-recon#01 Publish the exceptions-recon contract; finance#01 Publish the finance contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] E1: portfolio transfer waits for pending sync or block, then completes.
- [ ] E2: blocked device's later push is quarantined; receipts post once.
- [ ] E3: conflicting edits are kept for supervisor decision.
- [ ] E4: cash shortage raised and tracked.
- [ ] E5: provisional close approved by an independent user; a critical item blocks month-end.
