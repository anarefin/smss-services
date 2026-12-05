# 08: Offline grace period and rule-cited blocking messages

**Requirements:** FR-DFA-003, FR-DFA-052

**What to build:** If the device has not synced for the configured grace period (7 days [Default]), capture is blocked and only viewing and sync stay available. This ticket also sets up the shared way every blocked action explains itself: the reason appears in the user's language and cites the rule, using the rule snapshot from sync (for example "Notice period not complete: recovery allowed from 18 Dec"). Later capture flows reuse this mechanism.

**Blocked by:** #06 Officer portfolio on device, centre purge and Home screen

**Status:** ready-for-agent

- [ ] FR-DFA-003: given the last successful sync was more than the grace period ago, when the officer starts any capture flow, then it is blocked and viewing and sync still work.
- [ ] FR-DFA-003: the grace period (7 days [Default]) comes from the rule snapshot with its rule key and version; a test changes the snapshot value and the block moves with it.
- [ ] FR-DFA-052: every blocking screen shows the reason in the user's language, cites the rule (key and the human-readable condition) and the date or amount that will lift it.
- [ ] FR-DFA-052: server rejections (stable problem+json or per-command reason codes) map to the same localised, rule-citing message component.
- [ ] A test fails if any capture flow blocks without a reason message.
