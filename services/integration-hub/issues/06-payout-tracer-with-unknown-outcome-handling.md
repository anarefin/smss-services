# 06: Payout port tracer — payout, name lookup, status query and evidence to payment-tracker

**Requirements:** INT-010

**What to build:** The first end-to-end port: payment-tracker sends a payout through the Payout port, the hub's simulator adapter instructs SIM-MM, and every callback or status-query result is normalised and delivered to payment-tracker as evidence (D-05). AccountNameLookup runs through the same adapter. A timed-out payout is never resent: the attempt stays UNKNOWN until the status query resolves it. This ticket owns the INT-010 adapter scenario list for the payout family and proves it against the simulator triggers.

**Blocked by:** #04 Outbound call resilience and masked request/response logging; #05 Signed callback intake, stored raw and processed asynchronously; payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)

**Status:** ready-for-agent

- [ ] Acceptance (INT-010): Given trigger 903 on beneficiary MSISDN M, when payout P to M times out, then no second instruction is sent, the attempt stays unknown, the status query returns SUCCEEDED after 10 minutes, and P is settled exactly once with the simulator's provider reference
- [ ] INT-010 happy path: payout to MSISDN 000–899 → ACCEPTED, then callback normalised to SUCCEEDED evidence via payment-tracker `POST /payments/{ptxId}/evidence`
- [ ] INT-010 duplicate callback (906): evidence delivered once (idempotency key on the hand-over); duplicate stored raw and ignored
- [ ] INT-010 late callback after status query (907) and out-of-order callbacks: final state not regressed; evidence idempotent
- [ ] INT-010 insufficient float: FAILED with the provider-neutral reason code
- [ ] INT-010 name mismatch (909): AccountNameLookup returns the registered name so the caller detects the mismatch
- [ ] INT-010 reversal after success (908): hub.PaymentReversalReported published through the outbox in the same transaction as the stored callback
- [ ] INT-010 provider outage: circuit opens, work queues, no data loss (relies on #04)
- [ ] Status-query polling honours each profile's finality rules (status query availability, final status)
- [ ] Tests named after INT-010; coverage ≥90 % lines on the service package
