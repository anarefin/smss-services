# 11: Repeat-loan eligibility on loan closure

**Requirements:** FR-MEM-040, FR-MEM-041 (+ D-21)

**What to build:** When loan-servicing reports a loan closed as settled, the service computes the member's advisory eligibility for the next cycle from max DPD, late-instalment count, group standing, attendance and any open complaint or AML referral, storing the result with the rule version. A member with a written-off loan is flagged so a new application needs an approver one level above normal.

**Blocked by:** #05 NIDA e-KYC, AML screening and member readiness; #07 Groups, memberships and group lifecycle; aml#01 Publish the aml contract: screening, risk, eligibility flag, MLRO case and STR APIs; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); compliance-reporting#01 Publish the compliance-reporting contract; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view); rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] loan.LoanClosed consumed via inbox; outcome settled triggers eligibility using the performance summary (max DPD, late-instalment count)
- [ ] collections.AttendanceSummarised stored per member and month; compliance.ComplaintOpened / ComplaintResolved maintain an open-complaint flag
- [ ] AML input is only the neutral eligibility flag (refer_to_mlro); no AML case detail stored
- [ ] Eligibility evaluated through rule-engine evaluate; result (eligible cycle, maximum amount from the ladder, reasons) stored with rule key and version; advisory only
- [ ] Written-off outcome marks the member not automatically eligible and sets an approval-level uplift of one that the approval matrix applies (FR-MEM-041)
- [ ] Duplicate events produce no second result
- [ ] RLS test for each new table; tests named after FR-MEM-040, FR-MEM-041
