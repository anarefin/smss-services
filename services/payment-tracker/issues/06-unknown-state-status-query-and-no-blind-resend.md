# 06: Unknown state, status query and no blind resend

**Requirements:** FR-SHR-042, §16.3

**What to build:** Completes the §16.3 payout attempt state machine for the uncertain path: an attempt in sent or accepted with no final status within the provider's timeout becomes unknown and payment-tracker issues a status query through the hub; a new attempt for the same ptx_id is allowed only when every earlier attempt is failed with provider evidence, so money is never sent twice blindly.

**Blocked by:** #05 Settlement evidence and the three independent facts (accepted, settled, reconciled)

**Status:** ready-for-agent

- [ ] Attempt states are exactly created, sent, accepted, unknown, succeeded, failed, reversed; any transition not in the §16.3 table is rejected with problem+json and a stable code (tested for every invalid pair).
- [ ] Given an attempt in sent or accepted, when the provider's configured timeout passes with no final status, then it becomes unknown, payments.AttemptStateChanged is written in the same transaction, and a status query is sent via the hub Payout port.
- [ ] Given an attempt in unknown, when the status query or a callback returns final success, then it becomes succeeded; final failure, then failed (reusing #05 evidence handling).
- [ ] Given any earlier attempt for a ptx_id in created, sent, accepted, unknown or succeeded, when a new attempt is requested, then it is refused with problem+json and a stable code.
- [ ] Given every earlier attempt is failed with provider evidence, when a new attempt is requested with an `Idempotency-Key`, then attempt n+1 is created in state created.
- [ ] An attempt that stays unknown beyond its status-query window raises exception.Raised for operations follow-up (D-04).
- [ ] Tests are named after FR-SHR-042; ≥ 90 % line coverage on the service package.
