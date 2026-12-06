# 23: Payout transaction creation, beneficiary check and release approval

**Requirements:** FR-ORG-050, FR-ORG-051, FR-ORG-052

**What to build:** For a contracted application the service creates one payout transaction (ptx_id UUIDv7) with net amount, channel and beneficiary, verifies the beneficiary name with the provider where the channel supports it, and requires a second approver to release unless the amount is under the MFI's auto-release limit. A name mismatch blocks the payout for verification.

**Blocked by:** #22 Loan agreement and guarantor disclosure; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events); rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] Exactly one payout per application: ptx_id (UUIDv7), amount = principal minus upfront-deducted fees per product version, channel (mobile money, bank transfer, TIPS via bank, cash at branch), beneficiary account and name
- [ ] Beneficiary check via AccountNameLookup (SIM-MM name lookup or SIM-BANK account check); result stored with provider_mode = SIMULATED
- [ ] Name mismatch above the fuzzy threshold (from the rule engine) blocks the payout for verification (process A, E4), exercised with the 19.4 name-mismatch trigger
- [ ] Release requires a second approver (institution-iam task, not the maker) unless amount is below the MFI auto-release limit ([Default] zero, from the rule engine)
- [ ] Idempotency-Key on payout:release; RLS test for payout; tests named after FR-ORG-050..052
