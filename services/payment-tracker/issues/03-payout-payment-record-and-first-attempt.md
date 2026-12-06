# 03: Payout payment record and first attempt (created → sent → accepted)

**Requirements:** FR-SHR-040

**What to build:** customer-origination's LoanPayout workflow (or any caller creating an outgoing money movement) creates a payment with a ptx_id and its first attempt; payment-tracker sends the instruction to the integration-hub Payout port, records the provider acknowledgement as the instruction_accepted fact, and publishes each attempt transition. GET /payments/{ptxId} shows the payment, attempts and facts.

**Blocked by:** #02 Service skeleton – boots on smss-chassis with tenancy, RLS baseline, outbox/inbox and Compose health; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events); smss-chassis#16 Temporal worker and workflow conventions (tenant-aware workers, deterministic IDs, activity idempotency)

**Status:** ready-for-agent

- [ ] Flyway adds the payment and attempt tables with `mfi_id NOT NULL`, RLS and FORCE ROW LEVEL SECURITY; an RLS test per table proves MFI B cannot read MFI A's payments.
- [ ] POST /payments records ptx_id (UUIDv7 supplied by the caller), direction, MFI, purpose (loan_payout, collateral_refund, overpayment_refund, collection), amount (exact decimal, NUMERIC(18,2)), channel, and beneficiary; an invalid purpose or non-positive amount returns problem+json with a stable code.
- [ ] POST /payments without `Idempotency-Key` is rejected; a repeat with the same key returns the original result and creates no second payment or attempt.
- [ ] Given a new payment, when it is created, then attempt 1 is in state created; when sent to the hub Payout port it moves to sent; when the provider acknowledges it moves to accepted and the instruction_accepted fact is recorded with provider reference, source and time.
- [ ] Each attempt transition saves the attempt and a payments.AttemptStateChanged outbox row in the same transaction, plus an audit_outbox record.
- [ ] The LoanPayout activities published in the contract are served and invoke the same service logic.
- [ ] All provider calls go only through integration-hub (no host outside the Compose network); records derived from the hub carry `provider_mode = SIMULATED`.
- [ ] Open question: CONTRACTS.md says payment-tracker consumes origination.LoanApproved (terms), but FR-ORG-050 has origination create the payout itself; confirm what payment-tracker must do on LoanApproved (pre-register an expected payout, or nothing) before implementing that consumer.
- [ ] Tests are named after FR-SHR-040; ≥ 90 % line coverage on the service package.
