# 04: Critical paging and close blockers

**Requirements:** FR-SHR-081

**What to build:** When a critical exception is raised, exceptions-recon pages the MFI's finance lead and the SSE on-call through notifications. Finance (period close) and institution-iam (branch-day close) learn which open exceptions block their close through `exceptions.StatusChanged` with the blocks-close flag, and users can list the exceptions blocking a given close. A demo raises a critical exception, shows the page being sent and the close showing its blocker until it is resolved.

**Blocked by:** #03 Exception register: raise, list, assign, resolve; notifications#01 Publish the notifications contract: consumed-event subscriptions, template administration, delivery-status read API and reporting view

**Status:** ready-for-agent

- [ ] FR-SHR-081: Given a critical exception is raised, when it is stored, then a page is sent to the MFI's finance lead and the SSE on-call via notifications, and the page attempt is recorded on the exception
- [ ] FR-SHR-081: Given a notifications failure, when paging fails, then the attempt is retried and the failure is visible on the exception; the exception itself is never lost
- [ ] FR-SHR-081: Given open exceptions flagged blocks-close for a branch-day or period, when GET /exceptions is filtered by that close scope, then exactly those blocking exceptions are returned
- [ ] `exceptions.StatusChanged` carries the blocks-close flag on raise and on resolve so finance and institution-iam can clear the blocker
- [ ] Whether an exception blocks close is decided from rule-engine data per type and severity (rule key and version recorded), not hard-coded
- [ ] Paging the same exception twice on redelivery does not happen (inbox/idempotency test)
- [ ] Tests named after FR-SHR-081; ≥90 % line coverage on the service package
- [ ] Open question: notifications' published contract has no paging endpoint yet; a change request to notifications may be needed
- [ ] Open question: which severities/types block a branch-day close versus a period close (FR-FIN-023 and FR-FIN-050 name critical exceptions; financial exceptions are not specified)
