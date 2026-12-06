# 04: Outbound call resilience and masked request/response logging

**Requirements:** INT-003

**What to build:** Every outbound port call gets timeouts per provider profile, retries only for idempotent operations, a circuit breaker per provider per MFI, and full request and response logging with personal data masked. These apply to simulator calls unchanged, so provider-sim latency rules and outage windows exercise them: when a provider is down the circuit opens, work queues and nothing is lost.

**Blocked by:** #03 Per-MFI adapter binding with credentials in Vault; provider-sim#01 Publish the provider-sim contract (control API, simulated provider surfaces, interim formats)

**Status:** ready-for-agent

- [ ] INT-003: timeout is configured per provider profile; a delayed-response rule beyond it yields UNKNOWN (for non-idempotent operations) or UNAVAILABLE, never SUCCEEDED/FAILED guessed
- [ ] INT-003: only operations declared idempotent (e.g. status query, name lookup, enquiry, statement fetch) are retried; a payout instruction is never retried blindly
- [ ] INT-003: circuit breaker keyed per provider profile per MFI — an outage for MFI A's sim-mpesa does not open MFI B's circuit
- [ ] INT-003: Given a provider-sim outage window, when calls fail fast, then the circuit opens, outstanding work is queued durably and drains after the window closes with no data loss
- [ ] INT-003: every request and response is logged in full with personal data (names, NIDA numbers, MSISDNs, account numbers) masked through the chassis masking library; a test asserts no unmasked value in logs
- [ ] Queued work table has RLS and an RLS test; tests named after INT-003
