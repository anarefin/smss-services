# 22: SSE admin console: MFI register, onboarding, tenancy and support access

**Requirements:** UI for FR-PLT-001, FR-PLT-002, FR-PLT-003, FR-PLT-030, FR-PLT-031, FR-PLT-032, FR-PLT-040, FR-SHR-005

**What to build:** SSE platform operators keep the MFI register, admit MFIs, run onboarding and tenancy placement, handle suspension, take-over and exit, and view platform metering. They never see MFI business data. An SSE support engineer requests time-limited access to one MFI (naming the reason and a duration of at most 72 hours [Default]). Only after that MFI's admin approves can they see the MFI's data, and every screen view in that session is logged.

**Blocked by:** #03 Audit of sensitive-screen views and exports; #04 Single task inbox with SLA, priority, delegation and decide; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] SSE operator navigation has no MFI business screens; a test confirms an SSE operator token gets 403 or 404 on MFI business endpoints.
- [ ] Onboarding, suspension and exit workflows show their workflow state from institution-iam; every action carries an `Idempotency-Key`.
- [ ] FR-SHR-005: support access needs a request naming the MFI, reason and duration (max 72 hours [Default], from the rule engine with key and version); the MFI admin approves it in their inbox; access ends automatically and every screen view is audited.
- [ ] Open question: no support-access request or approval endpoint is in CONTRACTS-INDEX; a change request to institution-iam is needed (raised in #01).
