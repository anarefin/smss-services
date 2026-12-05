# 12: Collections follow-up and formal recovery workspace

**Requirements:** UI for FR-COL-001, FR-COL-030, FR-COL-031, FR-COL-032, FR-COL-034, FR-COL-040, FR-COL-041, FR-COL-042, FR-COL-043, FR-COL-044

**What to build:** Officers and branch managers see due lists by officer and date and work follow-up cases from the web. They log contacts with outcome codes and promises, and raise a restructure request from a hardship report. For formal recovery they issue recovery notices, run recovery actions only once their notice periods have passed, and manage registered external debt collectors.

**Blocked by:** #04 Single task inbox with SLA, priority, delegation and decide; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Due lists with cursor pagination per officer and date.
- [ ] Contact logging with the outcome codes from collections; conduct-control refusals (hours, frequency) are shown with the rule-cited reason.
- [ ] Recovery notice issue carries an `Idempotency-Key`; later recovery actions are disabled until the server-reported eligible date, with a message such as "Notice period not complete: recovery allowed from 18 Dec".
- [ ] Debt-collector register shows licence data; charges claimed are limited to those in the agreement, as returned by the server.
