# 05: Settlement evidence and the three independent facts (accepted, settled, reconciled)

**Requirements:** FR-SHR-041

**What to build:** integration-hub calls POST /payments/{ptxId}/evidence with payout callbacks and status-query results (D-05); payment-tracker classifies each piece of evidence with the provider's finality rules, records the settled fact only on authoritative evidence (final callback, status-query result or statement line), moves the attempt to succeeded or failed, and publishes payments.PaymentSettled so finance, customer-origination, loan-servicing and collections can act. The reconciled fact is recorded separately when Finance matches the payment to a statement.

**Blocked by:** #04 Per-provider settlement and finality rules

**Status:** ready-for-agent

- [ ] POST /payments/{ptxId}/evidence requires `Idempotency-Key`; the same evidence delivered twice records one fact and one transition.
- [ ] The three facts instruction_accepted, settled and reconciled are independent: each is stored with its source (callback, status query, statement line, finance match) and time, and setting one never sets another.
- [ ] Given an attempt in accepted or unknown, when final-success evidence arrives, then the attempt becomes succeeded, the settled fact is recorded, and payments.AttemptStateChanged and payments.PaymentSettled (ptx_id, purpose, amount, evidence source, value date) are written to the outbox in the same transaction.
- [ ] Given an attempt in accepted or unknown, when final-failure evidence arrives, then the attempt becomes failed with the provider-neutral reason code and the evidence is stored.
- [ ] Non-final evidence is stored but causes no transition.
- [ ] Evidence for an unknown ptx_id returns problem+json with a stable code and raises exception.Raised (D-04).
- [ ] Open question: the mechanism by which Finance reports a reconciliation match (FR-SHR-041 "reconciled") is not in any contract; implement the reconciled fact only once the change request raised in #01 is resolved.
- [ ] Tests are named after FR-SHR-041; ≥ 90 % line coverage on the service package.
