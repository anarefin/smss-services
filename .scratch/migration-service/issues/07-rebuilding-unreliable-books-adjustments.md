# 07: Rebuilding unreliable books – evidenced adjustments with independent review above materiality

**Requirements:** FR-MIG-010

**What to build:** Where the MFI's ledger cannot be trusted, the operator rebuilds the opening position from loan registers, passbooks or confirmations, cash counts and bank statements by recording adjustments in staging, each with evidence and reason. Adjustments above the materiality threshold need independent review by someone outside the MFI's finance team before they count.

**Blocked by:** #06 Liabilities and GL tie-out with the validation report document; documents#01 Publish the documents contract; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] An adjustment cannot be saved without a reason and at least one evidence document (stored through documents) of type loan register, passbook/confirmation, cash count or bank statement.
- [ ] Materiality threshold = lower of 1 % of portfolio or TZS 1,000,000 **[Default]**, read from the rule engine with key + version recorded on the adjustment, never hard-coded.
- [ ] Given an adjustment above the threshold, when submitted, then it stays pending until approved by a reviewer who is not in the MFI's finance team; the maker cannot approve it (maker-checker), and a reviewer from the MFI's finance team is refused with problem+json and a stable code.
- [ ] Adjustments are never edited or deleted once submitted; a correction is a reversing adjustment plus a replacement.
- [ ] Adjustment tables have `mfi_id NOT NULL`, RLS and FORCE ROW LEVEL SECURITY, with RLS tests; adjustment and outbox/audit rows are saved in one transaction; POSTs require `Idempotency-Key`.
- [ ] Every adjustment with its evidence is available for the opening-balance certificate (FR-PLT-021).
- [ ] Tests are named after FR-MIG-010; ≥ 90 % line coverage on the service package.
