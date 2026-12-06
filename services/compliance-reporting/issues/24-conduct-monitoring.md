# 24: Conduct monitoring dashboard and control tests

**Requirements:** FR-CMP-040, RPT-C03

**What to build:** A daily conduct controls dashboard and alerts covering refusal notices beyond 7 days, collateral releases beyond 30 days, recovery started without notice (control test), contacts outside permitted hours, complaints near SLA, statements not generated, fees charged not in the agreement, and loans with interest computed other than reducing balance (control test).

**Blocked by:** #03 Reporting store and CDC-fed reporting projector; #20 Complaint capture, acknowledgement and SLA clocks; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] FR-CMP-040: each of the eight controls has a check over the reporting store and an alert raised as exception.Raised with owner role and SLA
- [ ] Thresholds (7 days refusal notice, 30 days collateral release, permitted contact hours) read from the rule engine with key and version shown on each alert
- [ ] Recovery-without-notice uses collections.RecoveryNoticeIssued (eligible from) vs recovery activity; any hit is a control failure
- [ ] Resolved conditions resolve their alert (exception.Resolved)
- [ ] RPT-C03: conduct controls dashboard, daily, with the §20 header and export
- [ ] Tests named after FR-CMP-040, RPT-C03, one per control
