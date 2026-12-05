# 10: IdentityVerification, CreditBureauEnquiry and CreditBureauFile ports

**Requirements:** D-06 (identity and bureau port slice; no additional SPEC ID)

**What to build:** customer-origination verifies members against SIM-NIDA and enquires SIM-CRB-A/B through the provider-neutral ports; compliance-reporting submits the monthly bureau file through CreditBureauFile and receives acceptance or rejection as hub.SubmissionAcknowledged / hub.SubmissionRejected; bureau disputes arrive as hub.CrbDisputeReceived. Timeouts and outages map onto UNKNOWN/UNAVAILABLE so callers follow their outage routes.

**Blocked by:** #04 Outbound call resilience and masked request/response logging; #05 Signed callback intake, stored raw and processed asynchronously

**Status:** ready-for-agent

- [ ] IdentityVerification: match (score ≥ 0.95), no record (9001), mismatch score 0.40 (9002), timeout (9003 → UNKNOWN) and unavailable (9004 → UNAVAILABLE) map to the neutral model with match score, name and date of birth
- [ ] CreditBureauEnquiry returns structured summary plus report document reference; 9011 → UNKNOWN timeout, 9012 → UNAVAILABLE outage
- [ ] CreditBureauFile submission returns a correlation id; acceptance/rejection arrives as hub.SubmissionAcknowledged / hub.SubmissionRejected with that correlation id and rejection file reference
- [ ] Injected bureau dispute → hub.CrbDisputeReceived (bureau, dispute ref, subject), outbox in same transaction
- [ ] KYC results and CRB reports carry provider_mode = SIMULATED; personal data masked in logs; RLS test per new table
