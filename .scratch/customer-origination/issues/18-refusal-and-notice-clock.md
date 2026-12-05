# 18: Refusal with coded reason and 7-day notice clock

**Requirements:** FR-ORG-021, BR-ORG-006

**What to build:** An approver refuses an application with a coded reason; the application becomes refused, origination.ApplicationRefused is emitted (notifications sends the SMS in the member's language), a printable refusal letter is produced, and a 7-day notice clock starts. The clock stops when the notice is delivered or the letter is marked handed over; tasks breaching day 5 escalate to the branch manager.

**Blocked by:** #17 Approval matrix and approval decisions; documents#01 Publish the documents contract; notifications#01 Publish the notifications contract: consumed-event subscriptions, template administration, delivery-status read API and reporting view

**Status:** ready-for-agent

- [ ] refuse (pending_approval → refused) requires a reason code (CAPACITY, CRB_ADVERSE, KYC_FAIL, POLICY_LIMIT, COLLATERAL_INSUFFICIENT, OTHER) and records the decision
- [ ] Decision and origination.ApplicationRefused (reason code, notice due) outbox row saved in one transaction; notice due = refusal + 7 calendar days (period from the rule engine)
- [ ] Refusal letter rendered in the member's language through the documents service; marking it handed over stops the clock
- [ ] Scheduler escalates to the branch manager any open notice at day 5 (from the rule engine)
- [ ] The refusal event carries a correlationId; the 7-day clock starts from notifications.NoticeDelivered for that id, and NoticeUndelivered opens a follow-up task for a paper notice (G2).
- [ ] Tests named after FR-ORG-021
