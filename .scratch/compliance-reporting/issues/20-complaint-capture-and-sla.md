# 20: Complaint capture, acknowledgement and SLA clocks

**Requirements:** FR-CMP-030, FR-CMP-031, BR-CMP-005

**What to build:** Staff capture a complaint from any channel (branch, DFA, phone, SMS keyword, email, letter, BoT referral) with complainant, member and loan links, category and description. The complaint moves received → acknowledged with an acknowledgement number, its SLA clock starts from the received time by category, and an alert fires at 75 % of the SLA. Other services learn of it through compliance.ComplaintOpened and notifications through compliance.ComplaintAcknowledged.

**Blocked by:** #02 Service skeleton on smss-chassis with tenant context, inbox/outbox and health in Compose; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] FR-CMP-030: all listed fields captured (complainant, member link, loan link, channel, category per BoT categories OI-13, description, received date and time, acknowledgement sent, assigned officer, resolution, final decision letter, satisfied yes/no, escalated to BoT)
- [ ] Capture requires Idempotency-Key; invalid category returns problem+json with a stable code
- [ ] FR-CMP-031 / BR-CMP-005: SLA due computed from received time by category – credit facilities 14 days, loan statement request 48 hours, mobile financial services 12 hours – values read from the rule engine with rule key and version stored on the complaint
- [ ] FR-CMP-031: breach alert at 75 % of the SLA (raised as exception.Raised with the SLA)
- [ ] Complaint and complaint_event saved with compliance.ComplaintOpened (complaint, member, loan, disputed amount) in one transaction; acknowledgement publishes compliance.ComplaintAcknowledged (acknowledgement number, SLA due)
- [ ] complaint and complaint_event tables have `mfi_id`, RLS and RLS tests
- [ ] Tests named after FR-CMP-030, FR-CMP-031, BR-CMP-005
