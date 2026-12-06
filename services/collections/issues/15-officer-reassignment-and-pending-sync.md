# 15: Officer reassignment, pending-sync check and portfolio transfer

**Requirements:** FR-DFA-043

**What to build:** When centres move to another officer, institution-iam first asks collections whether the old officer's device has unsynced items (D-22) and waits until it has pushed or been blocked. On institution.PortfolioTransferred collections moves centres, due lists, custody context and open follow-up cases to the new officer with history kept, and acknowledges the transfer to institution-iam.

**Blocked by:** #11 DFA device registry and sync push; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Pending-sync endpoint for an officer reports whether the officer's device has unsynced items (based on last sync, sequence and outstanding commands).
- [ ] FR-DFA-043: Given an old device still available, when the transfer is requested, then the pending-sync check returns pending until its receipts have been pushed.
- [ ] On PortfolioTransferred, centres and their due lists and follow-up cases move to the new officer from the effective date with history preserved; then the transfer is acknowledged via institution-iam; a redelivered event does not acknowledge twice.
- [ ] The next pull for the new officer's device contains the transferred centres; the old officer's device receives tombstones.
- [ ] Tests named after FR-DFA-043; cross-MFI isolation test on the pending-sync endpoint.
