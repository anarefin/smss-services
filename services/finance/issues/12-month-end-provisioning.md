# 12: Month-end provisioning

**Requirements:** FR-FIN-030, FR-FIN-031

**What to build:** Once month-end classification is frozen (`loan.LoanClassifiedMonthEnd`), finance computes the required provision per loan. It is outstanding principal (and accrued interest only if MFI policy says so) times the rate for its class: general rates from BR-LSV-007, housing loans per BR-LSV-008. Cash collateral is not deducted. Finance posts only the change from the previous month. An MFI may set higher rates per class, never lower.

**Blocked by:** #07 Posting rules for loan-servicing events; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved; smss-loan-math#05 Classification, provisioning and portfolio ratios (PAR)

**Status:** ready-for-agent

- [ ] Flyway creates the provision run table (as-of, figures, rule versions); `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-FIN-030: Rates per class come from the rule engine (BR-LSV-007: 1 %, 5 %, 25 %, 50 %, 100 %; housing per BR-LSV-008), with rule key and version stored on the run
- [ ] FR-FIN-030: Inclusion of accrued interest is a rule-engine parameter ([Default] principal only), not hard-coded
- [ ] FR-FIN-030: Cash collateral is not deducted from the provision base (OI-09); golden-vector test
- [ ] FR-FIN-030: Given last month's provision, when the run completes, then one journal posts the increase (Dr provision expense / Cr loan loss provision) or decrease (reverse)
- [ ] FR-FIN-030: A run is refused until classification is frozen for the period; a rerun for the same period does not double-post
- [ ] FR-FIN-031: Given an MFI rate lower than the regulatory rate for a class, when set, then it is refused; a higher rate is used
- [ ] Calculation code has 100 % branch coverage with golden vectors; tests named after FR-FIN-030 and FR-FIN-031
