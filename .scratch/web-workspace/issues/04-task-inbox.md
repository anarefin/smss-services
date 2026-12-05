# 04: Single task inbox with SLA, priority, delegation and decide

**Requirements:** FR-SHR-031 (UI), FR-SHR-001 (UI)

**What to build:** Every staff user has one task inbox showing their approval tasks from all services, with SLA, priority and business key. Each task has a deep link to the record. The user can approve or reject with a comment, and can set an out-of-office delegate within the same or a higher role. The inbox uses institution-iam's task API, and the requesting service carries out the decision.

**Blocked by:** #02 BFF and SPA skeleton: sign-in, role-aware shell, bilingual formats; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-SHR-031: inbox lists the user's tasks with SLA due time, priority and business key, sorted by SLA, with cursor pagination.
- [ ] FR-SHR-031: delegation lets the user pick an out-of-office delegate of the same or higher role for a date range; the inbox shows delegated tasks.
- [ ] Decide (approve or reject with comment) sends an `Idempotency-Key`; a double click produces one decision.
- [ ] FR-SHR-001 (acceptance): given loan L prepared by user U, when U opens the approval task for L, then the approve action is not offered, and a direct API call returns 403 with code SOD_VIOLATION, which the SPA shows in the user's language.
- [ ] Deep links open the owning workspace screen for the business key.
