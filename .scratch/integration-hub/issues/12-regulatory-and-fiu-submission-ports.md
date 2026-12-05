# 12: RegulatorySubmission and FiuSubmission ports with complaint referrals

**Requirements:** D-06 (regulatory port slice; no additional SPEC ID)

**What to build:** compliance-reporting submits BoT returns through RegulatorySubmission and aml submits STRs through FiuSubmission; acknowledgements and rejections from SIM-BOT and SIM-FIU are published as hub.SubmissionAcknowledged / hub.SubmissionRejected with the correlation id returned at submission. BoT complaint referrals injected on the simulator arrive as hub.ComplaintReferralReceived.

**Blocked by:** #04 Outbound call resilience and masked request/response logging; #05 Signed callback intake, stored raw and processed asynchronously

**Status:** ready-for-agent

- [ ] Submission returns a correlation id; acknowledgement → hub.SubmissionAcknowledged (port, correlation id, ack ref)
- [ ] File name containing REJECT or a reject-next rule → hub.SubmissionRejected (port, correlation id, reason, rejection file ref)
- [ ] Complaint referral → hub.ComplaintReferralReceived (BoT ref, complainant, details)
- [ ] Submissions carry provider_mode = SIMULATED; events saved with outbox row in one transaction; RLS test per new table
