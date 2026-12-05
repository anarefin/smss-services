# 10: Back-dated payment recalculation and maker-checker payment reversal

**Requirements:** FR-LSV-021, FR-LSV-027

**What to build:** A payment whose value date is before the loan's last processed date triggers recalculation from that value date: interest, penalties and arrears re-run, and only the differences are posted as adjusting transactions dated today with the original value date. A payment reversal (bounced deposit, provider reversal, proven error) is maker-checker, recomputes the loan from the payment's value date and emits RepaymentReversed.

**Blocked by:** #05 Nightly daily interest accrual per branch; #07 Late penalties and maker-checker fee/interest waivers; #09 Immutable schedule versions and reschedule (due dates only); payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view); smss-loan-math#09 Back-dated payment recalculation (roll back, replay, adjustment deltas)

**Status:** ready-for-agent

- [ ] FR-LSV-021: Given a payment with value date V earlier than the last processed date, when allocated, then the loan is recalculated from V; penalties that would not have arisen are reversed; past transactions are never edited, only adjusting entries are posted.
- [ ] FR-LSV-021: A late sync alone never creates arrears (DPD uses the payment value date, BR-LSV-001).
- [ ] FR-LSV-027: A reversal request (Idempotency-Key required) creates an approval task; on approval the allocation is reversed, the loan is recomputed from the payment's value date and RepaymentReversed (original event ref) is emitted; payments.PaymentReversed is consumed as a trigger source.
- [ ] FR-LSV-027: A reversal coded as cash custody shortage is rejected with a stable problem code (process B, E3).
- [ ] Recalculation that changes schedule amounts creates a new schedule version with cause back-dated recalculation.
- [ ] Tests named after requirement IDs (including golden vectors from 15.3); ≥90 % line coverage on service package.
