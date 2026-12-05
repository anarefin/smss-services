# 24: LoanPayout saga send and PayoutConfirmed

**Requirements:** FR-ORG-053, FR-ORG-057

**What to build:** On approved release the LoanPayout Temporal workflow asks payment-tracker to send the instruction (ptx_id plus attempt number as idempotency reference) and the application moves to payout_pending. Accepted, settled and reconciled states are tracked separately; on settlement evidence the application becomes disbursed and origination.PayoutConfirmed is emitted so loan-servicing activates the loan.

**Blocked by:** #23 Payout transaction creation, beneficiary check and release approval; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view); payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view); smss-chassis#16 Temporal worker and workflow conventions (tenant-aware workers, deterministic IDs, activity idempotency)

**Status:** ready-for-agent

- [ ] release payout (contracted → payout_pending) only when payout approved and beneficiary verified; starts the LoanPayout workflow
- [ ] Workflow calls payment-tracker payments with ptx_id and attempt number; reads status with GET payments by ptxId
- [ ] payments.AttemptStateChanged and payments.PaymentSettled consumed via inbox; instruction accepted, settled and reconciled tracked as separate states
- [ ] Only settlement evidence moves payout_pending → disbursed; status and origination.PayoutConfirmed (ptx_id, value date = provider credit date, evidence reference, beneficiary name and MSISDN/account) saved in one transaction
- [ ] loan.LoanActivated consumed to link the loan to the application
- [ ] Workflow activities call service methods; tests named after FR-ORG-053, FR-ORG-057
