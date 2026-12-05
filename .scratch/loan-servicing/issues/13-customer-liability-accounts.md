# 13: Customer liability accounts, overpayments and LC-04 block

**Requirements:** FR-LSV-072, FR-LSV-073, FR-LSV-023, FR-LSV-052

**What to build:** Each member can hold liability accounts for cash collateral, cash guarantee, loan insurance guarantee and compulsory savings, with movements receive, refund and transfer between the same member's loans (with consent). Excess payments become an overpayment liability refunded through a payment-tracker payout. Applying liabilities to a loan is blocked pending LC-04, and individual money lender MFIs cannot open these accounts. Every movement emits LiabilityMovement for finance.

**Blocked by:** #04 Repayment allocation in strict order (including partial payments); institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)

**Status:** ready-for-agent

- [ ] FR-LSV-072: Movements receive, refund and transfer (same member, consent recorded) update the balance append-only and emit LiabilityMovement (type, movement, amount, member, loan) in the same transaction.
- [ ] FR-LSV-072: Daily reconciliation of liability balances to the segregated bank account (BR-LSV-010; FR-FIN-022) raises exception.Raised on mismatch.
- [ ] FR-LSV-073: Given an MFI of type individual money lender, creating a liability account returns problem+json with a stable code (reg. 23(3)).
- [ ] FR-LSV-023: Given a payment exceeding total outstanding, the excess is not applied to income; it becomes an overpayment liability and a refund payout (purpose overpayment_refund) is requested from payment-tracker per MFI policy; payments.PaymentSettled closes the refund.
- [ ] FR-LSV-052: Any "apply" movement of cash collateral to any loan (including written-off loans) is blocked with a stable code and the liability is flagged for manual decision (LC-04).
- [ ] Refund payout records carry provider_mode = SIMULATED from the payment evidence.
- [ ] RLS test for liability and liability transaction tables; tests named after requirement IDs; ≥90 % line coverage on service package.
