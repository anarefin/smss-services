# 05: Event-driven transaction monitoring rules raising MLRO alerts

**Requirements:** FR-CMP-051

**What to build:** aml consumes loan.RepaymentAllocated, collections.PaymentReceived (with payer identity) and origination.PayoutConfirmed (with beneficiary) through CDC and evaluates monitoring rules: repayment far above instalment, early full repayment of a large loan shortly after disbursement, repeated third-party payers, cash receipts above a threshold, structuring below the threshold, payout beneficiary not the borrower. A rule hit opens an alert that becomes an MLRO case. Thresholds are configurable per MFI.

**Blocked by:** #04 MLRO cases from alerts and screening reviews with tipping-off controls; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); customer-origination#01 Publish the customer-origination contract; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Each of the six rules has a test named after FR-CMP-051 with a triggering and a non-triggering case.
- [ ] Thresholds come from per-MFI configuration with rule key and version recorded on each alert; none hard-coded.
- [ ] Consumed events are deduplicated through the inbox; replays raise no duplicate alerts.
- [ ] Alert and case are created with outbox/audit rows in one transaction.
- [ ] Monitoring state needed across events (payer history, disbursement dates) lives only in the aml schema, filled from events.
