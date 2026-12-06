# 08: Loan products, versions and fee definitions

**Requirements:** FR-MEM-030, FR-MEM-032, BR-MEM-002, BR-MEM-003, BR-MEM-005, BR-LSV-008

**What to build:** An MFI admin defines a loan product with all §7.4 attributes and fee definitions as a draft version, and changing a live product creates a new version while existing loans keep theirs. Product parameters are validated against a JSON Schema; interest is reducing balance only, and fees without a BoT approval reference are refused where the rule requires one.

**Blocked by:** #02 Service skeleton on smss-chassis with tenancy, outbox and inbox baseline; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] Product version carries every §7.4 attribute (code, sw/en names, lending model, purposes/sectors, housing flag, amount/tenor ranges, repayment frequency, rate range, interest basis, grace, fees, late penalty, collateral, compulsory savings, insurance, eligibility rules, repeat-loan ladder, approval route, rounding) in params validated by JSON Schema
- [ ] Interest method is reducing balance only; a flat-rate configuration is refused (BR-MEM-002)
- [ ] Interest basis default Actual/365 and instalment rounding default TZS 100 come from the rule engine ([Default]; key and version recorded), not code
- [ ] Cash collateral % and compulsory savings refused for individual money lenders
- [ ] Housing flag stored and exposed so loan-servicing can apply housing classification (BR-LSV-008)
- [ ] Fee definition: name, type (processing, insurance_premium, late_penalty, recovery_cost, statement_on_request, other), basis, timing, VAT treatment, GL account, BoT approval reference; money as NUMERIC(18,2)
- [ ] A fee without a BoT approval reference cannot be added to a product new after the rule date, nor raised (BR-MEM-003; rule date from the rule engine)
- [ ] Changing a live product creates a new version; earlier versions are immutable and existing applications/loans keep their version (BR-MEM-005)
- [ ] GET products lists versions; POST version requires Idempotency-Key
- [ ] RLS test for product, product_version and fee_definition; tests named after FR-MEM-030, FR-MEM-032
