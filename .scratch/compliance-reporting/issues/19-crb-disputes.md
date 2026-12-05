# 19: CRB disputes with a 15-working-day clock

**Requirements:** FR-CMP-023, BR-CMP-002

**What to build:** A dispute received from a bureau (hub.CrbDisputeReceived, raised from the simulator console in this edition) or from a borrower opens a dispute case with a 15-working-day clock. The officer investigates, records the outcome and corrected data, which are sent back to the bureau and logged.

**Blocked by:** #17 Monthly CRB file generation and pre-submission validation; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events); rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] FR-CMP-023: hub.CrbDisputeReceived (inbox-recorded) opens a dispute case; a borrower-raised dispute is captured via API with Idempotency-Key
- [ ] BR-CMP-002: due date = received + 15 working days, period read from the rule engine with rule key and version stored on the case
- [ ] Outcome and corrected data are sent back through integration-hub and logged with who and when; correction is included in the next CRB file
- [ ] A case not closed by its due date raises exception.Raised to the compliance owner role
- [ ] crb_dispute table has `mfi_id`, RLS and RLS test
- [ ] Open question: which integration-hub port/operation carries the dispute response back to the bureau (CreditBureauFile has no dispute response listed)
- [ ] Tests named after FR-CMP-023, BR-CMP-002
