# 12: Go-live automated proof: pilot end-to-end run, port contract suites and no-egress in every environment

**Requirements:** §24.4 (automated bullets), INT-011 (ref), INT-012 (ref), INT-005 (ref: proof run; enforcement owned by platform-compose), INT-011 (moved from integration-hub)

**What to build:** A release-candidate run that executes all §24.2 suites and the §24.3 isolation suite, the pilot MFI end-to-end proof on synthetic Tanzanian data (origination, verified payout, activation, allocation, balanced accounting, reversal, reconciliation), every integration-hub port contract suite against its simulator adapter, and the no-egress test in every environment, producing one go-live evidence report.

**Blocked by:** #02 Cross-MFI isolation suite (§24.3) as a blocking release gate; #03 Suite A – member to active loan: happy paths, E1 duplicate/NIDA mismatch, E2 refusal; #04 Suite A – E3 approval expired with new KFS, E4 payout timeout, failure and beneficiary mismatch; #05 Suite B – collection paths: E1 late sync, E2 partial/excess/unidentified, E3 cash short at hand-over; #06 Suite B – arrears, recovery and closure: E4 DPD, E5 recovery lock, E6 settled/written off/cancelled; #07 Suite C – event to books: posting failure, critical break, post-close item, corrected return; #08 Suite D – branch day and DFA: reassignment, lost device, sync conflict, cash shortage, provisional close; #09 Restructure suite: lending-policy criteria, maker-checker, new schedule version, classification held; #10 Month-end suite: classification freeze, provisioning, period close, BoT return, CRB file and rejection loop; #11 Onboarding suite: admit, configure, migrate in both modes, certify, go live; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] All §24.2 suites and §24.3 pass on the release candidate.
- [ ] INT-011 pilot proof passes with balanced accounting and reconciliation.
- [ ] Every port contract suite passes with the simulator adapter (INT-012).
- [ ] No-egress test passes in every environment profile (INT-005).
- [ ] One evidence report collects results and versions of every package.
- [ ] INT-011: INT-011: Given a synthetic member, when the flow runs origination → NIDA/CRB → payout (verified by callback or status query) → activation → C2B repayment → allocation → reversal → statement reconciliation, then every step completes, accounting balances, and reconciliation against the simulator statement shows no unexplained difference
- [ ] INT-011: Every provider-derived record in the run carries provider_mode = SIMULATED
- [ ] INT-011: Run is repeatable from the same seed (SIM-005) and documented as an acceptance artefact
- [ ] INT-011: Open question: whether this proof is executed and owned in the qa-e2e suite (D-19) with integration-hub as requirement owner, since it needs every business service's features, not only their contracts
