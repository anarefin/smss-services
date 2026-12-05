# 09: Journal reversal and manual journals under maker-checker

**Requirements:** FR-FIN-013, FR-FIN-014

**What to build:** Journals cannot be changed. A finance user corrects one by requesting a reversal plus a replacement journal, linked to each other. Both post only after maker-checker approval. Manual journals need an attachment stored in documents and go through maker-checker. Any line on a restricted (control) account needs a second approval from a finance lead before posting.

**Blocked by:** #05 Versioned posting rules under maker-checker; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] FR-FIN-013: Given a posted journal, when any update or delete is attempted, then it is refused (API and database level); the test proves no UPDATE/DELETE path exists
- [ ] FR-FIN-013: Given an approved correction, when executed, then a reversal journal and a new journal post, each linked to the original and to each other
- [ ] FR-FIN-014: Given a manual journal without an attachment reference, when submitted via POST /journals, then it is refused with problem+json (stable code)
- [ ] FR-FIN-014: Given a manual journal, when submitted (Idempotency-Key), then a task is raised in institution-iam and it posts only on an approving `institution.TaskDecided`; the maker cannot approve
- [ ] FR-FIN-014: Given a manual journal touching a control account, when the first approval arrives, then it waits for a second finance-lead approval before posting
- [ ] Manual journals must balance (same database constraint); posting writes journal, `finance.MoneyPosted` outbox row and audit record in one transaction
- [ ] Tests named after FR-FIN-013 and FR-FIN-014; ≥90 % line coverage on the service package
