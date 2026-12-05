# 05: Scenario engine with rules, one-off overrides and deterministic outcomes

**Requirements:** SIM-003, SIM-005

**What to build:** The scenario engine every simulator consults to decide an operation's outcome: first a one-off override queued for that reference, then the first matching scenario rule (by MSISDN, NIDA number, account number, paybill or file name), then the provider profile's default behaviour with an optional configured random failure rate. Testers manage rules and overrides through `/sim/v1/rules` and `/sim/v1/overrides`. The §19.4 default triggers are seeded as rules in every non-production environment. With the same seed, rules and inputs, outcomes and provider references are identical, so scenario tests replay exactly in CI.

**Blocked by:** #04 Simulator console API access, audit and per-MFI state view

**Status:** ready-for-agent

- [ ] SIM-003: evaluation order is override → matching scenario rule → profile default (with optional random failure rate); a test covers each level winning over the next
- [ ] SIM-003: an override is consumed once — the next operation on the same reference falls through to rules
- [ ] SIM-003: every §19.4 trigger row is seeded as a rule in non-production environments and can be changed or extended per environment; seeded rules are visible via GET `/sim/v1/rules`
- [ ] `GET, POST, DELETE /sim/v1/rules` and `POST /sim/v1/overrides` work as published; POSTs require Idempotency-Key; conflicting rules return a stable problem+json code; every change audited
- [ ] SIM-005: Given the same seed, rules and inputs, when a scenario is run twice, then outcomes and provider references are identical (including runs where the random failure rate is non-zero)
- [ ] Rules and overrides tables carry `mfi_id` with RLS; RLS test per table
- [ ] Tests named after SIM-003 and SIM-005; coverage ≥90 % lines on the service package
