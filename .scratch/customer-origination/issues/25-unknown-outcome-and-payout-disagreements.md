# 25: Unknown payout outcomes, retries and disagreements

**Requirements:** FR-ORG-054, FR-ORG-055 (+ D-04)

**What to build:** When a payout attempt times out or gets no callback, the saga never resends; it queries attempt status with backoff, and only a provider-confirmed failure allows a new attempt under the same ptx_id. While unconfirmed the application stays payout_pending, and any disagreement between provider evidence and internal records goes to the finance lead's exception queue with evidence attached.

**Blocked by:** #24 LoanPayout saga send and PayoutConfirmed; exceptions-recon#01 Publish the exceptions-recon contract

**Status:** ready-for-agent

- [ ] Acceptance (FR-ORG-054): Given attempt 1 for ptx_id X times out, when the operator presses retry, then no new instruction is sent; the system shows "status query in progress"; and only after the provider returns FAILED for attempt 1 is attempt 2 created with the same ptx_id
- [ ] Status-query backoff 30 s, 2 min, 10 min, then hourly for 24 h ([Default], from the rule engine with key and version)
- [ ] While payout_pending: no schedule, no interest and not reported as disbursed (no PayoutConfirmed emitted)
- [ ] Disagreement between provider evidence and internal records raises exception.Raised (owner role finance lead, evidence attached) in the same transaction; exceptions.StatusChanged consumed to update the payout
- [ ] Tests named after FR-ORG-054, FR-ORG-055 using provider-sim timeout/failure triggers
