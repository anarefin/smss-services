# 04: Repayment allocation in strict order (including partial payments)

**Requirements:** FR-LSV-020, FR-LSV-022, FR-LSV-026

**What to build:** When collections reports a validated PaymentReceived, loan-servicing allocates it to the loan in the regulated order, updates schedule lines and running paid amounts, records an allocation transaction, and emits RepaymentAllocated with the component split, value date and loan state after. Partial payments are allocated as far as they go and leave the instalment partially paid.

**Blocked by:** #03 Loan activation from payout, first schedule and loan view; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); smss-loan-math#08 Penalty charging and repayment allocation waterfall (pure functions)

**Status:** ready-for-agent

- [ ] FR-LSV-020: Given overdue and current instalments, when a payment is allocated, then the order is overdue interest, overdue fees and penalties, overdue principal (oldest instalment first), then current-due components in the same order, then future principal as prepayment (BR-LSV-002).
- [ ] FR-LSV-022: Given a payment smaller than the amount due, when allocated, then it is applied as far as it goes and the instalment status becomes partially_paid.
- [ ] FR-LSV-026: Each allocation emits RepaymentAllocated (component split, value date, balances after) via the outbox in the same transaction as the allocation transaction.
- [ ] A redelivered PaymentReceived (same event_id) allocates nothing a second time.
- [ ] Amounts reaching future principal are handed to the prepayment path (#11); any excess over total outstanding is handed to the overpayment path (#13) and is never applied to income.
- [ ] Transactions are append-only; RLS test for each new table; tests named after requirement IDs; ≥90 % line coverage on service package.
