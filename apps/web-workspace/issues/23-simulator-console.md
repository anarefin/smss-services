# 23: Simulator console (non-production)

**Requirements:** UI for SIM-006

**What to build:** In Dev, Test, UAT and Demo, a simulator operator uses a console section of the admin console to play the outside world. They view and reset simulator state per MFI and manage scenario rules and one-off overrides. They trigger inbound events (C2B payments, bank credits, bounced deposits, provider reversals, CRB disputes, BoT complaint referrals, insurer claim decisions), open and close outage windows, inspect outboxes and inboxes, download generated statements and files, and (where allowed) advance simulated time. The console is absent in production and never shows MFI business screens.

**Blocked by:** #02 BFF and SPA skeleton: sign-in, role-aware shell, bilingual formats; provider-sim#01 Publish the provider-sim contract (control API, simulated provider surfaces, interim formats)

**Status:** ready-for-agent

- [ ] SIM-006: every listed function calls the matching provider-sim `/sim/v1/*` endpoint; state-changing calls carry an `Idempotency-Key`.
- [ ] Only the sim_operator role sees the console; it is not built or not routed in production (configuration test).
- [ ] Clock advance is offered only in Dev, Test and Demo (SIM-007, OI-26).
- [ ] Every console action is audited (FR-SHR-070, through #03 or provider-sim's own audit).
