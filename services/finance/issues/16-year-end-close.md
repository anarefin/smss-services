# 16: Year-end close

**Requirements:** FR-FIN-052

**What to build:** After December closes, year-end close moves all income and expense balances to retained earnings and opens the new financial year on 1 January (BR-FIN-001). A demo closes a year and shows zero income/expense balances and the matching retained-earnings movement.

**Blocked by:** #15 PeriodClose workflow and closed-period rules

**Status:** ready-for-agent

- [ ] FR-FIN-052: Given December is closed, when year-end close runs, then one balanced journal moves every income and expense account balance to retained earnings, per branch dimension
- [ ] FR-FIN-052: The new financial year opens with periods starting 1 January; financial-year boundaries come from the rule engine (BR-FIN-001), rule key and version recorded
- [ ] Year-end close is idempotent and needs finance-lead approval via institution-iam task
- [ ] The 13th adjustment period remains available for audit adjustments until the year's statements are final
- [ ] Tests named after FR-FIN-052; ≥90 % line coverage on the service package
