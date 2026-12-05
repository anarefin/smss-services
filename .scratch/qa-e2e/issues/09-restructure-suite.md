# 09: Restructure suite: lending-policy criteria, maker-checker, new schedule version, classification held

**Requirements:** §24.2 Restructure, FR-LSV-042 (ref: proved here, owned by loan-servicing)

**What to build:** A scenario that restructures a loan only when lending-policy criteria are met, through maker-checker, producing a new schedule version while the loan's classification is held as FR-LSV-042 requires.

**Blocked by:** #01 End-to-end harness: bring up the Compose stack, seed MFIs, drive provider-sim and simulated time; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view); rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] A restructure failing the criteria is refused with RULE_BLOCKED and rule key.
- [ ] The maker cannot approve; a second approver completes it.
- [ ] A new schedule version exists and the old one is kept.
- [ ] Classification stays held per FR-LSV-042 after restructure.
