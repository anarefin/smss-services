# 07: Groups, memberships and group lifecycle

**Requirements:** FR-MEM-020, FR-MEM-021, FR-MEM-022, FR-MEM-023, BR-LSV-004 (+ D-12)

**What to build:** Staff form a group in a centre with leader, secretary, treasurer, members and meeting schedule, take it through forming, training, recognised, active, suspended and dissolved, and move members between groups with history kept. Recognition requires recorded financial education sessions. Every group change is published as customer.GroupChanged so collections and loan-servicing (which applies joint-liability past-due) stay in sync; centre changes from institution-iam are applied.

**Blocked by:** #05 NIDA e-KYC, AML screening and member readiness; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] Group has name, centre, formation date, leader, secretary, treasurer, members, meeting schedule and joint-liability flag
- [ ] Member count min/max from the rule engine ([Default] 5–30; rule key and version recorded); activation outside the range refused with a stable problem code
- [ ] Lifecycle forming → training → recognised → active → suspended / dissolved; recognition refused unless the MFI's mandatory financial education sessions are recorded with date, topics and attendance (reg. 57)
- [ ] A member belongs to at most one group per centre at a time; moving groups closes the old membership (from/to dates) and keeps history
- [ ] Joint-liability flag published in customer.GroupChanged (group, centre, memberships, joint liability) in the same transaction as each change; past-due application itself is loan-servicing's (BR-LSV-004)
- [ ] institution.CentreChanged consumed through the inbox and applied to local centre references
- [ ] Idempotency-Key on group create, member add/move and lifecycle commands
- [ ] RLS test for group and group_membership tables; tests named after FR-MEM-020..023
