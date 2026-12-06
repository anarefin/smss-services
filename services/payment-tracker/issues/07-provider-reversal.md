# 07: Provider reversal of a succeeded payment

**Requirements:** D-06, D-08 (decision additions; no SPEC ID)

**What to build:** When integration-hub reports a provider reversal or bounced bank deposit (hub.PaymentReversalReported), payment-tracker matches it to the attempt by provider transaction ID, moves a succeeded attempt to reversed within the provider's reversal window, and publishes payments.PaymentReversed so finance, loan-servicing and collections can reverse their own records.

**Blocked by:** #06 Unknown state, status query and no blind resend; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] hub.PaymentReversalReported is consumed through the inbox; a duplicate event_id has no further effect.
- [ ] Given a succeeded attempt and reversal evidence within the provider's reversal window, then the attempt becomes reversed, the evidence is stored with source and time, and payments.AttemptStateChanged and payments.PaymentReversed (ptx_id, purpose, reversal evidence) are written to the outbox in the same transaction.
- [ ] Given reversal evidence for an attempt not in succeeded, or outside the reversal window, or for an unknown provider transaction, then no transition happens and exception.Raised is published.
- [ ] The original settled fact is never edited or deleted; the reversal is an additional recorded fact.
- [ ] Tests are named after the reversal scenarios; ≥ 90 % line coverage on the service package.
