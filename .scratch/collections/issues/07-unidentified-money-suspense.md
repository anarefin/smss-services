# 07: Unidentified money to suspense, linking, refund and escalation

**Requirements:** FR-COL-014

**What to build:** Money whose reference matches nothing goes to suspense with an owner and ageing, never to income, and finance is told (collections.ReceiptSuspended, D-08). Staff resolve a suspense item by linking it to a loan under maker-checker (suspense → validated, PaymentReceived and SuspenseResolved) or by refunding it through payment-tracker (suspense → refunded, SuspenseRefunded). Aged items escalate to the finance lead.

**Blocked by:** #06 Held receipts, supervisor decision and receipt reversal; finance#01 Publish the finance contract; payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)

**Status:** ready-for-agent

- [ ] FR-COL-014: Given a receipt whose reference matches no member or loan, when it is processed, then it enters status suspense with an owner and ageing and ReceiptSuspended (receipt, amount, channel, value date) is emitted in the same transaction; it is never posted to income.
- [ ] Linking to a loan is maker-checker; on approval suspense → validated, PaymentReceived emitted once and SuspenseResolved (receipt, linked loan, approver) emitted.
- [ ] Refund is requested through payment-tracker; on payments.PaymentSettled for the refund, suspense → refunded and SuspenseRefunded (receipt, refund ptx_id) emitted.
- [ ] Suspense items older than 30 days `[Default]` (rule-engine key + version recorded) escalate to the finance lead via an exception/task.
- [ ] State-changing calls require `Idempotency-Key`; errors are problem+json with stable codes.
- [ ] Tests named after FR-COL-014; RLS test for any new table; ≥90% line coverage on the service package.
