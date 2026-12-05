# 22: Loan insurance claims and proceeds applied to the loan

**Requirements:** FR-SHR-102

**What to build:** When a death is recorded on an insured loan, a claim opens with notification and documents; it is submitted to SIM-INS through the hub, and the insurer's decision returns as hub.ClaimDecisionReceived. Proceeds arriving through SIM-BANK are applied to the loan, which closes as deceased_settled_by_insurance; any surplus is refunded to the estate. Claim ageing is reported.

**Blocked by:** #18 Settlement, closure outcomes, settlement declaration and collateral release; #20 Applying a borrower's death to open loans; #21 Loan insurance setup, enrolment at payout, premiums and bordereau (feature flag); integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events); payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)

**Status:** ready-for-agent

- [ ] FR-SHR-102: Given DeathRecorded on an insured loan, a claim opens (InsuranceClaimOpened: claim, loan, cause) with required documents tracked and status visible.
- [ ] FR-SHR-102: hub.ClaimDecisionReceived (approve, partial, reject) updates the claim and emits InsuranceClaimDecided.
- [ ] FR-SHR-102 / FR-LSV-080: Proceeds received (payments.PaymentSettled) are applied to the loan in allocation order; InsuranceProceedsApplied emitted; if fully settled the loan closes with outcome deceased_settled_by_insurance; any surplus is refunded to the estate as a liability refund.
- [ ] FR-SHR-102: Claim ageing (days open by status) is reported.
- [ ] Provider-derived records carry provider_mode = SIMULATED; tests use provider-sim scenario triggers; tests named after requirement IDs; ≥90 % line coverage on service package.
