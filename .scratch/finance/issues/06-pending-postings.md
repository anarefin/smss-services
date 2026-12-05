# 06: Posting failures held as pending postings

**Requirements:** FR-FIN-012

**What to build:** When an event cannot be posted (no rule, closed account or validation error), finance holds it as a pending posting with its reason. It alerts the finance lead through a financial `exception.Raised`. The upstream customer transaction is never blocked or erased. Once the rule or account is fixed, the finance lead retries or approves each pending posting. Month-end close can read whether pending postings are zero or each one is approved and listed.

**Blocked by:** #05 Versioned posting rules under maker-checker; exceptions-recon#01 Publish the exceptions-recon contract

**Status:** ready-for-agent

- [ ] FR-FIN-012: Given an event with no matching rule, when consumed, then it is stored as pending_posting with reason, the inbox acknowledges it (no redelivery loop) and a financial `exception.Raised` is written to the outbox in the same transaction
- [ ] FR-FIN-012: Given a closed account or validation error, when posting, then the same pending_posting path applies and no partial journal exists
- [ ] FR-FIN-012: Given a pending posting whose cause is fixed, when retried, then it posts exactly once and `exception.Resolved` is emitted
- [ ] FR-FIN-012: Given pending postings at month-end, when the close check runs, then it passes only if the count is zero or every remaining item is approved (via institution-iam task) and listed
- [ ] Pending posting table has `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] Retry/approve endpoints require Idempotency-Key and return problem+json on invalid state
- [ ] Tests named after FR-FIN-012; ≥90 % line coverage on the service package
