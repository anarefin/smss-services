# 06: Officer portfolio on device, centre purge and Home screen

**Requirements:** FR-DFA-010, FR-DFA-012, FR-DFA-043

**What to build:** After sync, the device holds only the officer's portfolio: assigned centres, members, active loans and schedules, due lists for the next 7 days, open follow-up cases, product and fee definitions, templates, picklists and the rule snapshot. A branch manager's device holds the branch. When a centre is transferred away, its data is purged at the next sync, but only after its pending items have been pushed. The Home screen shows today's meetings, tasks, custody total, sync status and alerts from this local data.

**Blocked by:** #05 Sync tracer: push commands, then pull deltas

**Status:** ready-for-agent

- [ ] FR-DFA-010: local entities are exactly the listed portfolio set; a test with a pull fixture containing out-of-portfolio data shows it is not stored.
- [ ] FR-DFA-010: a branch-manager device stores the whole branch; a field-officer device stores only the officer's centres.
- [ ] FR-DFA-012: given centre C has pending items and is transferred away, when the device syncs, then C's pending items are pushed first and C's data is purged only after they are accepted, duplicate, rejected or held.
- [ ] FR-DFA-043 (client half): on officer reassignment the old device's pending receipts sync before its centres are purged; the new officer's device receives the moved centres with their history on its next pull.
- [ ] Home shows today's meetings, tasks, custody total, sync status and alerts, all from local data with no network access.
- [ ] Local data for the portfolio is stored with exact decimal money values; tests named after requirement IDs.
