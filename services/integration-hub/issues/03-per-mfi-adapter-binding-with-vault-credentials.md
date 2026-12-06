# 03: Per-MFI adapter binding with credentials in Vault

**Requirements:** INT-002

**What to build:** An SSE platform operator binds each capability of each MFI to a provider profile (for example sim-mpesa, sim-airtel, sim-crb-a) with a mode, endpoint and credentials. Mode accepts only simulator; live is reserved and rejected. Simulator credentials are generated per MFI at onboarding and stored in Vault under the MFI's path exactly as live credentials will be, and every port call resolves its binding and credentials at call time so credential handling is genuinely exercised.

**Blocked by:** #02 integration-hub skeleton on smss-chassis with no-egress proof; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [ ] INT-002: binding is per MFI and capability: provider profile, mode, endpoint, credential reference
- [ ] INT-002: Given a binding request with mode `live`, when it is submitted, then it is rejected by validation with a stable problem+json code and nothing is stored
- [ ] INT-002: simulator credentials are generated per MFI at onboarding and written to Vault under the MFI's path; the hub reads them from Vault per call (or a short-lived cache)
- [ ] INT-002: no credential appears in logs, config files, images, the database or API responses — a test scans log output and responses during a bound call
- [ ] A port call for an MFI with no binding for that capability fails with a stable problem+json code
- [ ] Binding changes require Idempotency-Key, are audited (before/after, credentials redacted) in the same transaction
- [ ] Binding table has RLS and an RLS test; an MFI never resolves another MFI's binding (§24.3)
- [ ] Open question: which component triggers simulator credential generation at onboarding stage 2 (institution-iam onboarding workflow calling the hub, or a hub-owned step) and how provider-sim learns the same credentials
