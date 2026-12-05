# 14: Group loan applications

**Requirements:** FR-ORG-004

**What to build:** For a group product, staff create one group application with a child application per member, each member's amount limited by the product's repeat-loan ladder, and record the group's approval of each member request with the meeting minute reference. The group application moves through the lifecycle as one unit.

**Blocked by:** #07 Groups, memberships and group lifecycle; #11 Repeat-loan eligibility on loan closure; #12 Loan application capture, submit and withdraw

**Status:** ready-for-agent

- [ ] Group application references an active group and a group lending-model product version; one child per participating member, each member ready
- [ ] Each member's amount within the product's ladder for that member's cycle and performance; breach refused with a stable problem code
- [ ] Group approval per member recorded with meeting minute reference; submit refused without it
- [ ] Tests named after FR-ORG-004
