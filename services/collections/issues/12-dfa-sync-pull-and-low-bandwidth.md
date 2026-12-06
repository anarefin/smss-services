# 12: DFA sync pull with cursors, due lists and low-bandwidth transport

**Requirements:** FR-COL-002, FR-DFA-022, FR-DFA-023, FR-DFA-024

**What to build:** After pushing, a device pulls delta sets per entity using server sequence numbers as cursors, served only from collections' own tables (D-12): members, groups, centres, products, rules, templates, loan positions and the officer's due lists for the next 7 days of meetings. Tombstones remove what the device must drop; a full resync happens only on new enrolment or cursor expiry. The protocol works over 2G/EDGE with gzip, resumable 256 KB photo chunks and 30-second latency tolerance.

**Blocked by:** #03 Due lists built from loan due positions; #11 DFA device registry and sync push

**Status:** ready-for-agent

- [ ] FR-COL-002: Given an officer with meetings scheduled, when the device pulls, then it receives due lists covering the next 7 days `[Default]` (rule-engine key + version recorded) of that officer's meetings, and nothing for other officers.
- [ ] FR-DFA-022: pull takes per-entity cursors and returns delta sets with tombstones since each cursor; pull never calls another service.
- [ ] FR-DFA-022: a cursor older than 30 days (or a new enrolment) returns a full-resync signal and a full set; otherwise no full set is sent.
- [ ] FR-DFA-023: responses are gzip-compressed; photo uploads accept 256 KB chunks and resume from the last acknowledged chunk; server timeouts tolerate 30 s latency.
- [ ] FR-DFA-024: background sync cadence (every 30 minutes, battery above 15% `[Default]`) is device behaviour owned by dfa-mobile; the server publishes the parameters through the rule pull and serves repeated on-demand and app-open syncs idempotently.
- [ ] Rules (rule.RuleVersionApproved) and templates (documents.TemplatePublished) and products (customer.ProductVersionApproved) are stored locally for pull.
- [ ] Cross-MFI isolation test on pull; RLS test for any new cursor table; tests named after each requirement ID.
