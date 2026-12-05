# 12: Restructure under lending policy with classification cure period

**Requirements:** FR-LSV-041, FR-LSV-042

**What to build:** A loan in cash-flow difficulty can be restructured (change of instalment amount or tenor) only against lending-policy criteria and maker-checker at the level the policy sets. The approved restructure creates a new schedule version, marks the loan restructured with a count, keeps its state, and emits LoanRestructured. Classification does not improve until the cure condition is met.

**Blocked by:** #08 Daily classification, month-end freeze and group default; #09 Immutable schedule versions and reschedule (due dates only); documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] FR-LSV-041: A restructure request (Idempotency-Key required) is checked against lending-policy criteria from the rule engine (rule key + version recorded) and creates an approval task at the policy-set level; a request failing criteria returns problem+json with a stable code.
- [ ] FR-LSV-041: On approval the record holds original contract, reason, revised schedule, effective date, borrower's signed agreement (document ref) and accounting effect; restructured = true, restructure count incremented; state unchanged (§16.2); LoanRestructured with new schedule version emitted.
- [ ] FR-LSV-042: Given a restructured loan, its class stays at the pre-restructure class until 3 consecutive instalments are paid on time ([Default], rule engine; OI-08), then classification follows DPD.
- [ ] Tests named after requirement IDs; ≥90 % line coverage on service package.
