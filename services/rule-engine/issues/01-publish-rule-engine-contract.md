# 01: Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Requirements:** None in SPEC.md (contract only; D-12)

**What to build:** In a services/rule-engine/contracts CC branch, publish the OpenAPI 3.1 file for POST /evaluate (rule keys + facts → decision + rule key and version), the explain read API that screens use to cite the regulation, rule and rule-version administration (draft, submit for approval, list upcoming), MFI tightening, and the JSON Schema for rule.RuleVersionApproved, plus the reporting view. Consumers can then stub the engine.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI under the rule-engine base path covers evaluate, explain, rule/version read and admin, upcoming-rules listing and MFI tightening; every state-changing call requires Idempotency-Key and documents problem+json codes (including RULE_BLOCKED).
- [ ] Evaluate response always carries rule key and version for each rule applied.
- [ ] rule.RuleVersionApproved JSON Schema (rule key, version, effective from) published (D-12).
- [ ] Reporting view published (D-09).
- [ ] CONTRACTS-INDEX row and a CC ledger section with a PENDING line per consumer.
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
