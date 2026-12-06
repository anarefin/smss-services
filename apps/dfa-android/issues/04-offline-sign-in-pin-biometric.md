# 04: Daily offline sign-in with PIN or biometric

**Requirements:** FR-DFA-002, FR-DFA-004

**What to build:** Each day the officer signs in without coverage using a 6-digit PIN or the device biometric, checked against a locally sealed credential. Whenever coverage exists the app refreshes its tokens online. Five wrong PINs wipe all local data except unsynced signed items and force an online sign-in. Unsynced receipts stay encrypted until a supervisor-authorised session syncs them.

**Blocked by:** #03 Device enrolment with a hardware-backed key

**Status:** ready-for-agent

- [ ] FR-DFA-002: PIN set at enrolment (6 digits); offline sign-in with the correct PIN or an enrolled biometric opens the app without network access.
- [ ] FR-DFA-002: with coverage, tokens are refreshed online in the background; a refresh failure never locks out an otherwise valid offline session.
- [ ] FR-DFA-002: given 4 failed PIN attempts, when a 5th wrong PIN is entered, then all local data is wiped except unsynced signed items, and the next sign-in must be online.
- [ ] FR-DFA-002: after a wipe, unsynced receipts stay encrypted and can only be pushed in a supervisor-authorised session; the officer alone cannot view or delete them.
- [ ] FR-DFA-004: deferred by D-26. No Play Integrity check, integrity port or root/emulator detection is built; a test or review checklist item confirms no such call exists.
- [ ] Open question: FR-DFA-002 does not define how a supervisor authorises the session that syncs kept receipts (supervisor online sign-in on the officer's device, or approval from web). Confirm before building that step.
