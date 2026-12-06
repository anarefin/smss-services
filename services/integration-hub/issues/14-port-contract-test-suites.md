# 14: Provider-neutral contract test suite per port

**Requirements:** INT-012

**What to build:** A reusable, provider-neutral contract test suite for each of the 13 ports that any adapter must pass before it can be bound to an MFI. In this edition the simulator adapters pass every suite in CI; a future live adapter runs the same suite against its sandbox, and binding refuses an adapter that has not passed.

**Blocked by:** #09 StatementFetch port for wallet and bank statements; #10 IdentityVerification, CreditBureauEnquiry and CreditBureauFile ports; #11 Sms and Email ports with delivery reports; #12 RegulatorySubmission and FiuSubmission ports with complaint referrals; #13 Insurance and ScreeningLists ports

**Status:** ready-for-agent

- [ ] INT-012: one suite per port (13), expressed only in the neutral model and outcome taxonomy, parameterised by adapter
- [ ] INT-012: every simulator adapter passes its suite on every commit (§24.1 Simulator level)
- [ ] INT-012: binding an MFI capability to an adapter without a recorded passing suite run is rejected with a stable problem+json code
- [ ] Suites include the outcome taxonomy cases (ACCEPTED, SUCCEEDED, FAILED with reason code, UNKNOWN, UNAVAILABLE) and provider_mode presence
- [ ] INT-011 end-to-end proof is owned by qa-e2e#12 (moved by decision Q3); this package supplies the port contract suites it runs.
