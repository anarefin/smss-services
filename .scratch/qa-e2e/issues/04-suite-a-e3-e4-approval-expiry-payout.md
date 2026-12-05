# 04: Suite A – E3 approval expired with new KFS, E4 payout timeout, failure and beneficiary mismatch

**Requirements:** §24.2 Suite A (E3, E4)

**What to build:** Scenarios showing an expired approval needs a new key facts statement before the agreement (E3), a payout timeout never triggers a blind resend, a confirmed failure allows a new attempt on the same ptx_id, and a beneficiary mismatch blocks payout (E4).

**Blocked by:** #03 Suite A – member to active loan: happy paths, E1 duplicate/NIDA mismatch, E2 refusal

**Status:** ready-for-agent

- [ ] E3: Given an approval past expiry (clock advanced), when the agreement is attempted, then a new KFS must be signed first.
- [ ] E4 timeout: Given SIM payout timeout, then no second payout is sent until a status query resolves it.
- [ ] E4 failure: Given a confirmed failure, then a new attempt uses the same ptx_id and settles once.
- [ ] E4 mismatch: Given a beneficiary name mismatch from account lookup, then the payout is blocked.
