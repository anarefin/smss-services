# 26: Cash payout at branch

**Requirements:** FR-ORG-056

**What to build:** For a cash-at-branch payout, the cashier records the payout against the teller drawer and the borrower signs a payout receipt; the signed receipt plus the till movement is the settlement evidence that completes the payout and emits PayoutConfirmed.

**Blocked by:** #24 LoanPayout saga send and PayoutConfirmed; documents#01 Publish the documents contract; payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)

**Status:** ready-for-agent

- [ ] Cashier records payout against a teller drawer reference; Idempotency-Key required
- [ ] Signed payout receipt stored with SHA-256 hash; settlement evidence = signed receipt + till movement (recorded through payment-tracker so finance receives payments.PaymentSettled per D-08)
- [ ] Settlement moves payout_pending → disbursed and emits origination.PayoutConfirmed in the same transaction
- [ ] Tests named after FR-ORG-056
