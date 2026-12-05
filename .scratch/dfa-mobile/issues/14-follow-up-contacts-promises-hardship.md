# 14: Follow-up: overdue list, contact logging, promises to pay, hardship

**Requirements:** §14.3 Follow-up module (no requirement ID)

**What to build:** The officer opens the overdue list from open follow-up cases on the device, logs calls and visits with an outcome code, records promises to pay with amount and date, and files a hardship report. Each becomes a queued command. Conduct rules that limit contacts are applied before capture, using the rule snapshot, and a blocked contact shows the rule-citing reason.

**Blocked by:** #06 Officer portfolio on device, centre purge and Home screen; #08 Offline grace period and rule-cited blocking messages

**Status:** ready-for-agent

- [ ] Overdue list from local open follow-up cases, sortable by DPD and amount overdue.
- [ ] Contact log captures type, date, time, who, outcome code (promise_to_pay, paid, unreachable, refused, dispute_raised, hardship), and promise amount and date (collections FR-COL-031), with GPS for visits.
- [ ] Hardship report is captured and queued for the server, which can open a restructure request (collections FR-COL-034).
- [ ] Contact-conduct limits (for example allowed hours, frequency) are evaluated from the rule snapshot with key and version; a blocked contact shows the FR-DFA-052 message.
- [ ] A contact on a loan already paid is still queued; the server keeps it as history (conflict rule §14.7).
