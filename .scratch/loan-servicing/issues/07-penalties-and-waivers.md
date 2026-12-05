# 07: Late penalties and maker-checker fee/interest waivers

**Requirements:** FR-LSV-011, FR-LSV-012

**What to build:** Late penalties are charged at end of day only where the agreement states them, after the product grace days and capped, as a separate component allocated with fees (FeeCharged emitted). Staff can request a fee or interest waiver coded by reason; it goes through institution-iam approval and, on approval, is applied without ever reducing principal and emits FeeWaived.

**Blocked by:** #06 End-of-day DPD, arrears transitions and daily due position; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); smss-loan-math#08 Penalty charging and repayment allocation waterfall (pure functions)

**Status:** ready-for-agent

- [ ] FR-LSV-011: Given an overdue instalment past the product grace days, when EOD runs, then a penalty is charged only if stated in the agreement (BR-COL-002), never above the cap; grace days, rate and cap come from the rule engine/product version with rule key + version recorded.
- [ ] FR-LSV-011: Penalties are a separate component, allocated together with fees; FeeCharged is emitted via the outbox.
- [ ] FR-LSV-011: Penalties are not charged for loans with the deceased flag (see #20).
- [ ] FR-LSV-012: A waive command (Idempotency-Key required) creates an approval task (D-24); on institution.TaskDecided approved the waiver is applied after re-checking the guard, and FeeWaived (fee type, amount, approver) is emitted; maker cannot approve own request.
- [ ] FR-LSV-012: A waiver is coded by reason and never reduces principal; an attempt targeting principal returns problem+json with a stable code.
- [ ] Waiver and penalty records are never updated in place; corrections reverse and replace.
- [ ] RLS test for each new table; tests named after requirement IDs; ≥90 % line coverage on service package.
