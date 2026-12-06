# 14: Daily liquid assets ratio monitoring

**Requirements:** FR-FIN-042

**What to build:** Every day finance computes the liquid assets ratio from the GL: cash, plus bank balances excluding the segregated collateral account, plus eligible treasury bills and bonds, divided by total assets. It raises an alert below the warning threshold. Below the regulatory minimum it records a breach and publishes `finance.LiquidityBreach`.

**Blocked by:** #04 Posting engine tracer: LoanActivated to balanced journal; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved; smss-loan-math#10 Capital and liquidity ratios

**Status:** ready-for-agent

- [ ] Flyway creates the liquidity snapshot table; `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-FIN-042: The segregated collateral account is excluded from the numerator (OI-10); golden-vector test
- [ ] FR-FIN-042: Alert threshold [Default] 6 % and breach threshold 5 % (BR-FIN-004) come from the rule engine; rule keys and versions stored on the snapshot
- [ ] FR-FIN-042: Given a ratio below 5 %, when the daily run completes, then `finance.LiquidityBreach` (figures) is saved with the snapshot in the same transaction
- [ ] Rerun for the same day produces one snapshot and no duplicate breach event
- [ ] Tests named after FR-FIN-042; ≥90 % line coverage on the service package
- [ ] Open question: which accounts count as eligible treasury bills and bonds per reg. 47(2) (account flag needed in the chart)
