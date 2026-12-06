# 10: Loan servicing commands, collateral register and insurance claims

**Requirements:** UI for FR-LSV-012, FR-LSV-040, FR-LSV-041, FR-LSV-050, FR-LSV-070, FR-LSV-071, FR-LSV-072, FR-SHR-100, FR-SHR-102

**What to build:** Branch staff request reschedules, restructures, write-offs and fee or interest waivers. Each goes to the right approver through the task inbox, and nothing is changed until it is approved. They keep the collateral register, follow the disposal workflow and see customer liability accounts. Where the MFI uses loan insurance, they set up insurers and policies and track claims.

**Blocked by:** #04 Single task inbox with SLA, priority, delegation and decide; #09 Loan account view, payoff quote and statements; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Reschedule, restructure, write-off and waive are requests showing "pending approval" until the checker decides; the maker cannot approve.
- [ ] Every command carries an `Idempotency-Key`; corrections are shown as reversal + replacement, never as edits of posted records.
- [ ] Collateral register create and view; the disposal workflow shows each reg. 41 step and blocks steps whose notice period has not run, with the rule-cited reason.
- [ ] Customer liability accounts (cash collateral, compulsory savings) are read-only views.
- [ ] Insurer and policy setup and claim status; insurer decisions are labelled as simulated.
