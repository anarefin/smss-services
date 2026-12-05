# 09: Regulatory profile and reporting calendar

**Requirements:** FR-CMP-001, FR-CMP-002, RPT-C05

**What to build:** Each MFI is assigned a regulatory profile (jurisdiction, provider type and flags such as housing_lender, digital_lender, holds_cash_collateral) that decides which outputs it must produce, their templates, calendar, approvers and submission channel. From the profile the service generates the MFI's reporting calendar of obligations, each with period, due date rule, preparer, approver and reminders, and a daily calendar status report shows what is due, late or done.

**Blocked by:** #02 Service skeleton on smss-chassis with tenant context, inbox/outbox and health in Compose; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] FR-CMP-001: assigning or changing a profile (Idempotency-Key required; audit record written) determines the set of obligations; changing a flag adds or removes obligations from the next period
- [ ] FR-CMP-002: calendar generated per MFI; each obligation has period, due date rule (e.g. "monthly, by day N after period end"), preparer and approver
- [ ] FR-CMP-002: reminders at T-5 and T-1 working days [Default] – offsets read from the rule engine, rule key and version recorded on each reminder; working days use the platform holiday calendar
- [ ] RPT-C05: regulatory calendar status, daily, with the §20 header, filters and export
- [ ] New tables (profile, obligation) have `mfi_id`, RLS and an RLS test; invalid profile returns problem+json with a stable code
- [ ] Open question: how reminders reach the preparer/approver – no reminder event to notifications is in the contracts (compliance.ReturnReady is the nearest); confirm channel or raise a change request
- [ ] Tests named after FR-CMP-001, FR-CMP-002, RPT-C05; ≥90 % line coverage on the service package
