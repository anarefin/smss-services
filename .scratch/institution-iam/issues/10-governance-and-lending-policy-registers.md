# 10: Governance register with regulatory alerts and lending policy register

**Requirements:** FR-INS-011, FR-INS-012

**What to build:** An MFI admin records board members, CEO, significant shareholders, internal auditor and external auditor engagements, and the system raises alerts when governance falls outside regulation. The lending policy register keeps versioned policies with board and BoT approvals, review dates and the policy parameters SMSS uses, so products and workflows can reference the version in force.

**Blocked by:** #06 MFI profile and organisation tree (regions, branches, centres); rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] FR-INS-011: register holds board members with nationality, CEO, shareholders at 5 % or more, internal auditor (qualification, appointment date) and external auditor engagements with engagement years
- [ ] FR-INS-011: board with fewer than two Tanzanians raises an alert, except where the provider type is individual money lender (no board required)
- [ ] FR-INS-011: external auditor entering a fourth consecutive year raises an alert (BR-INS-005)
- [ ] FR-INS-011: an auditor vacancy raises alerts at 60 and 90 days
- [ ] All thresholds (two Tanzanians, 5 %, 3 years, 60/90 days) come from the rule engine with key and version recorded on each alert; alerts are raised as exception.Raised through the outbox
- [ ] FR-INS-012: a policy version holds board approval date, BoT approval reference, effective date, next review due (3 years, BR-INS-002 via rule engine) and parameters: approval limits, follow-up procedures, restructuring criteria, write-off levels, staff-loan terms, processing-time target
- [ ] FR-INS-012: exactly one version is in force for a date; a query returns the version in force so products and workflows can reference it; policy versions are never edited in place
- [ ] Approval-limit bands per role are exposed for maker-checker and other services (FR-SHR-002)
- [ ] RLS test on every governance and policy table; tests named after FR-INS-011 and FR-INS-012
