# 04: Simulator console API access, audit and per-MFI state view

**Requirements:** SIM-006

**What to build:** The baseline of the simulator console API that the admin console's simulator section and test automation use: viewing simulator state per MFI, listing outboxes and inboxes, and downloading generated statements and files, all restricted to sim_operator and test-automation clients and with every action audited. Later simulator tickets plug their trigger and inspection endpoints into this baseline rather than each re-solving access and audit.

**Blocked by:** #03 Synthetic Tanzanian seed data and per-MFI reset

**Status:** ready-for-agent

- [ ] SIM-006: Given a user without the sim_operator role, when they call any `/sim/v1` endpoint, then the call is refused with a stable problem+json code
- [ ] SIM-006: every console action (read or write) is audited through the audit outbox in the same transaction as any state change (FR-SHR-070, D-03), recording actor, action, MFI, target and before/after where applicable
- [ ] SIM-006: state view per MFI lists seeded and accumulated simulator state (registry size, wallets/float, accounts, outbox/inbox counts, active rules, open outages)
- [ ] Every state-changing console call requires Idempotency-Key; replay returns the stored response; same key with a different body returns 409 IDEMPOTENCY_CONFLICT
- [ ] Lists use cursor pagination per §18.1
- [ ] Cross-MFI isolation: an operator scoped to MFI A cannot view MFI B state via any console endpoint (§24.3 suite)
- [ ] Tests named after SIM-006; coverage ≥90 % lines on the service package
