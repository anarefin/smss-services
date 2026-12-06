# 08: Inbound payments (C2B and bank credits) recorded and handed to collections

**Requirements:** D-05 (decision addition; no SPEC ID)

**What to build:** integration-hub calls POST /payments/inbound for every C2B and bank credit; payment-tracker records it as an incoming payment with ptx_id, purpose collection, payer, receiving account, provider transaction ID and value date, records the settled fact from the provider evidence, and publishes payments.InboundPaymentRecorded which collections consumes to create the receipt.

**Blocked by:** #05 Settlement evidence and the three independent facts (accepted, settled, reconciled); integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] POST /payments/inbound requires `Idempotency-Key`; the same provider transaction ID delivered twice creates one payment and one event.
- [ ] Given a C2B credit from the hub, when recorded, then a payment with direction incoming, purpose collection, amount, payer and receiving account exists for the MFI and payments.InboundPaymentRecorded (ptx_id, provider txn id, receiving account, payer, amount, value date) is written to the outbox in the same transaction.
- [ ] Inbound settlement is recorded as the settled fact with source and time; payments.PaymentSettled is published for the inbound payment as for outgoing ones (D-08).
- [ ] Records carry `provider_mode = SIMULATED`.
- [ ] Cross-MFI isolation: an inbound payment for MFI A is invisible to MFI B (tested).
- [ ] ≥ 90 % line coverage on the service package.
