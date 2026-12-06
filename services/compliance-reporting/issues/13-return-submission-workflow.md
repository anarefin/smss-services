# 13: Return submission through the configured channel

**Requirements:** FR-CMP-014

**What to build:** An approved return is submitted through the channel configured for its obligation (BoT portal upload, email with read receipt, or API) by a ReturnSubmission workflow that calls the integration-hub RegulatorySubmission port, which in this edition reaches SIM-BOT. The return moves to `submitted` and then to `acknowledged` or `rejected` when hub.SubmissionAcknowledged or hub.SubmissionRejected arrives. For manual portal upload the officer records the BoT acknowledgement reference.

**Blocked by:** #12 Return approval with MFA and frozen pack; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events); platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#16 Temporal worker and workflow conventions (tenant-aware workers, deterministic IDs, activity idempotency)

**Status:** ready-for-agent

- [ ] FR-CMP-014: every submission stores who, when, channel, file hash and acknowledgement reference (or rejection reason)
- [ ] The submitted file is watermarked as simulated and the submission record carries `provider_mode = SIMULATED` (INT-007)
- [ ] hub.SubmissionAcknowledged with the return's correlation id moves it to `acknowledged`; hub.SubmissionRejected moves it to `rejected` and raises exception.Raised to the compliance owner role
- [ ] Manual portal channel: recording the acknowledgement reference requires Idempotency-Key and an officer with the submit permission; recording twice is idempotent
- [ ] Workflow is retry-safe: a repeated submit for the same return does not create a second submission
- [ ] No call leaves the Compose network; only the integration-hub port is used
- [ ] Submission table has `mfi_id`, RLS and RLS test; tests named after FR-CMP-014
