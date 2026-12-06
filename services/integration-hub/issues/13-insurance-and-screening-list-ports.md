# 13: Insurance and ScreeningLists ports

**Requirements:** D-06, D-13 (insurance and screening port slice; no additional SPEC ID)

**What to build:** loan-servicing sends bordereaux and claims through the Insurance port to SIM-INS; claim decisions return as hub.ClaimDecisionReceived and bordereau acknowledgements as hub.SubmissionAcknowledged/Rejected. aml retrieves sanctions and PEP lists through ScreeningLists; a list version published on SIM-LIST arrives as hub.ScreeningListPublished.

**Blocked by:** #04 Outbound call resilience and masked request/response logging; #05 Signed callback intake, stored raw and processed asynchronously

**Status:** ready-for-agent

- [ ] Claim decision (approve, partial, reject) → hub.ClaimDecisionReceived (insurer, claim ref, decision, amount as NUMERIC(18,2))
- [ ] Bordereau acknowledgement/rejection → hub.SubmissionAcknowledged / hub.SubmissionRejected with correlation id
- [ ] New list version → hub.ScreeningListPublished (list, version, entries ref); list entries retrievable through the port by version
- [ ] Records carry provider_mode = SIMULATED; outbox in same transaction; RLS test per new table
