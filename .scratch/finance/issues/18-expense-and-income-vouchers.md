# 18: Expense and other-income vouchers

**Requirements:** FR-FIN-060

**What to build:** Small MFIs record expenses and other income in SMSS through simple vouchers with payee, account, branch, amount, tax lines and an attachment. Each voucher goes through maker-checker and posts a balanced journal on approval.

**Blocked by:** #09 Journal reversal and manual journals under maker-checker

**Status:** ready-for-agent

- [ ] Flyway creates voucher tables; `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-FIN-060: Given a voucher without an attachment, when submitted, then it is refused with problem+json
- [ ] FR-FIN-060: Given a voucher submitted (Idempotency-Key), when an approving `institution.TaskDecided` arrives from a different user, then a balanced journal including tax lines posts with branch on every line; a rejection posts nothing
- [ ] Approved vouchers are never edited; corrections use reversal + replacement
- [ ] Tests named after FR-FIN-060; ≥90 % line coverage on the service package
- [ ] Open question: tax types and rates for voucher tax lines (VAT, withholding) are not specified; take them from the rule engine once defined
