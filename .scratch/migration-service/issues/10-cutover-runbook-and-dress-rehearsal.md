# 10: Cutover runbook, dress rehearsal and hypercare

**Requirements:** §23.4

**What to build:** The SSE operator runs the cutover as a tracked runbook: freeze the source at close of business, final extract and load into staging with a validation report, reconciliation handed to institution-iam for the finance lead's opening-balance certificate, promotion to live, first branch day and DFA first full sync, then hypercare. A mandatory dress rehearsal on a full copy of the data must pass first.

**Blocked by:** #08 MFI approval and promotion from staging to live through owners' import APIs; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] The runbook records each of the five steps with actor, time and evidence; a step cannot start until the previous one is complete.
- [ ] Given no dress rehearsal on a full data copy whose validation report has no unexplained difference, when cutover is started, then it is refused with problem+json and a stable code.
- [ ] A dress-rehearsal batch is loaded and validated exactly like a real one but can never be promoted.
- [ ] Step 3 supplies the reconciliation results and every adjustment with evidence to institution-iam for the FR-PLT-021 certificate; promotion (step 4) is refused until institution-iam reports the certificate signed.
- [ ] Hypercare length = 2 weeks **[Default]**, read from the rule engine with key + version; during hypercare a daily reconciliation review and an issue log are recorded.
- [ ] Open question: the interface for the certificate hand-off and stage 3–5 gates with institution-iam is not in any contract (change request raised in #01).
- [ ] Runbook tables have `mfi_id NOT NULL`, RLS and FORCE ROW LEVEL SECURITY, with RLS tests.
- [ ] ≥ 90 % line coverage on the service package.
