# 07: Inbound money — C2B, USSD push, bank credits, reversals and unknown accounts

**Requirements:** D-05, D-06 (Collection port slice; no additional SPEC ID)

**What to build:** Borrower money arriving at the providers reaches SMSS only through the hub. C2B paybill payments and bank credits are normalised and passed to payment-tracker `POST /payments/inbound`; USSD push collection requests run through the Collection port; provider reversals and bounced bank deposits become hub.PaymentReversalReported; a callback for an unknown account becomes a platform exception raised by the hub. All of it is verifiable with the SIM-MM and SIM-BANK console triggers.

**Blocked by:** #06 Payout port tracer — payout, name lookup, status query and evidence to payment-tracker; payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view); smss-chassis#10 exception.Raised / exception.Resolved publisher and out-of-order event handling

**Status:** ready-for-agent

- [ ] A C2B payment triggered on provider-sim reaches payment-tracker `POST /payments/inbound` once, with provider txn id, receiving account, payer, amount and value date, carrying an idempotency key
- [ ] A bank credit reaches payment-tracker the same way
- [ ] Callback for paybill 999999 (unknown account) → exception.Raised (FR-COL-011, D-04/D-05) with type, severity, source record and owner role; nothing is sent to payment-tracker; raw callback kept
- [ ] Provider reversal and bounced bank deposit → hub.PaymentReversalReported with provider, provider txn id and reason (reversal, bounced deposit), saved with the outbox row in one transaction
- [ ] USSD push: payer ending 2 → FAILED (declined); ending 3 → UNKNOWN/timeout then resolved; other → ACCEPTED then SUCCEEDED
- [ ] Every record carries provider_mode = SIMULATED; RLS test per new table; tests named after the D-05 flows
