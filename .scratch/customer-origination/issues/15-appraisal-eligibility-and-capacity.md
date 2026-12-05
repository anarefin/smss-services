# 15: Appraisal: eligibility, repayment capacity and recommendation

**Requirements:** FR-ORG-010, FR-ORG-012, FR-ORG-013

**What to build:** An appraiser starts appraisal on a submitted application once the rule engine's eligibility check passes, the system computes the proposed instalment, net monthly surplus and debt-service ratio, the appraiser records the field visit and recommendation, and recommends it for approval or returns it to draft. A DSR above the product limit is a hard stop unless the next approval level overrides it.

**Blocked by:** #12 Loan application capture, submit and withdraw; aml#01 Publish the aml contract: screening, risk, eligibility flag, MLRO case and STR APIs; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved; smss-loan-math#01 Published versioned artifact – public calculation API surface, money/rounding conventions and golden-vector bundle format

**Status:** ready-for-agent

- [ ] start appraisal (submitted → in_appraisal) only if the synchronous rule-engine eligibility check passes: product rules, member status, concurrent loan limit, repeat-loan ladder, staff-loan flag, AML status; rule key and version stored
- [ ] Proposed instalment from smss-loan-math; net monthly surplus = income − expenses − existing obligations (CRB report and self-declared); DSR stored; all money BigDecimal
- [ ] DSR above the product limit ([Default] 50% of net income, from the rule engine with key and version) blocks recommend unless an override by the next approval level is recorded
- [ ] Appraisal record: field visit date and GPS, business notes, collateral valuation, recommended amount, tenor and rate within product range, appraiser, recommendation
- [ ] recommend (in_appraisal → pending_approval) requires a complete appraisal record and a CRB report attached or an override (guard checked against #16 data)
- [ ] return (in_appraisal or pending_approval → draft) requires a comment
- [ ] Idempotency-Key on commands; RLS test for appraisal table; tests named after FR-ORG-010, FR-ORG-012, FR-ORG-013
