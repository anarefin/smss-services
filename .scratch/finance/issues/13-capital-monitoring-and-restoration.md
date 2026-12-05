# 13: Daily capital monitoring and capital restoration case

**Requirements:** FR-FIN-040, FR-FIN-041

**What to build:** Every day finance computes core capital from the GL as defined in reg. 3: paid-up shares, capital grants, reserves, and retained earnings including the current-year result. It compares that with the MFI's minimum capital. Finance alerts at the warning threshold and on breach. On breach it publishes `finance.CapitalBreach`, opens a capital restoration plan case due in 30 days with quarterly capital targets, and blocks dividend declarations.

**Blocked by:** #04 Posting engine tracer: LoanActivated to balanced journal; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved; smss-loan-math#10 Capital and liquidity ratios

**Status:** ready-for-agent

- [ ] Flyway creates capital snapshot and restoration case tables; `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-FIN-040: Minimum capital comes from the rule engine (BR-FIN-002: TZS 20,000,000 or higher set by BoT for that MFI); alert threshold [Default] 110 % from the rule engine; rule keys and versions stored on the snapshot
- [ ] FR-FIN-040: Given core capital ≤ 110 % of minimum, when the daily run completes, then an alert is raised; given core capital below minimum, then `finance.CapitalBreach` (figures) is saved with the snapshot in the same transaction
- [ ] FR-FIN-041: Given a breach, when detected, then one restoration plan case opens with a deadline 30 days from the shortfall (BR-FIN-003, from the rule engine) and a template of quarterly capital targets (reg. 46(6))
- [ ] FR-FIN-041: While a breach is open, a dividend declaration is refused with problem+json (stable code) (BR-FIN-005)
- [ ] Daily rerun does not open a second case for the same breach
- [ ] Tests named after FR-FIN-040 and FR-FIN-041; ≥90 % line coverage on the service package
- [ ] Open question: SPEC has no dividend declaration function in finance; confirm where dividends are declared and how the block is enforced there
- [ ] Open question: which GL accounts make up each reg. 3 component (account tagging), and whether any deductions apply
