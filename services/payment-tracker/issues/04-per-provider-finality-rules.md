# 04: Per-provider settlement and finality rules

**Requirements:** FR-SHR-043

**What to build:** Each provider profile (including every simulated profile, SIM-010) carries its own settlement and finality configuration: which callback or status-query status is final success or final failure, the timeout after which an attempt with no final status becomes unknown, and the reversal window. payment-tracker reads these rules when interpreting evidence instead of hard-coding any provider behaviour.

**Blocked by:** #03 Payout payment record and first attempt (created → sent → accepted); integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] Finality rules are configuration per provider profile (final-success statuses, final-failure statuses, no-final-status timeout, reversal window), stored with `mfi_id` where MFI-specific, with RLS and an RLS test for any new table.
- [ ] Given two simulated provider profiles with different final statuses, when the same raw status arrives for each, then it is classified per its own profile (tested with both).
- [ ] Changing a profile's rules changes behaviour without a code change or redeploy; the rule version used is recorded on every classification.
- [ ] Open question: confirm whether finality rules are owned and served by integration-hub's provider profile (and fetched) or configured in payment-tracker; the SPEC says "configuration per provider" without naming the owner.
- [ ] Tests are named after FR-SHR-043.
