# 22: Platform usage metering and monthly usage statement

**Requirements:** FR-PLT-040

**What to build:** institution-iam consumes the daily platform.UsageReported events from every service, counts users and DFA devices itself (users directly from Keycloak), and produces a monthly usage statement per MFI covering active loans, members, users, DFA devices, SMS sent, provider calls priced from the INT-006 tariff table, and storage. The statement supports the SSE's cost-allocation method; pricing is configured by the SSE. It also publishes its own daily platform.UsageReported (D-23).

**Blocked by:** #02 Service skeleton on smss-chassis with tenant context, RLS baseline, outbox/inbox and health in Compose; #05 Keycloak realm, MFI organisations, token claims and password policy; #08 DFA device enrolment, blocking and joiner-mover-leaver revocation

**Status:** ready-for-agent

- [ ] FR-PLT-040: UsageReported events are recorded through the inbox (event_id first); a redelivered event does not double-count
- [ ] FR-PLT-040: monthly statement per MFI lists active loans, members, users, DFA devices, SMS sent, provider calls (simulated, priced from the tariff profile carried on the event) and storage
- [ ] FR-PLT-040: SSE configures pricing; amounts use chassis Money, never float
- [ ] User counts come from Keycloak; DFA device counts from the device registry
- [ ] Daily platform.UsageReported for institution-iam's own meters is written through the outbox
- [ ] Statement is visible only to the MFI and the SSE (cross-MFI isolation test); RLS test on usage tables; tests named after FR-PLT-040
