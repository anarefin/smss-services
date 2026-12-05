# 06: Finance reports – ledger, statements, budget and cash

**Requirements:** RPT-F01, RPT-F02, RPT-F03, RPT-F04

**What to build:** A finance user runs the trial balance, GL detail and journal listing on demand; the monthly statement of financial position, income statement, cash flow and changes in equity; budget vs actual against a budget the MFI uploads; and the daily cash, bank and wallet balances with reconciliation status, all from the reporting store.

**Blocked by:** #04 Report catalogue framework and daily portfolio reports

**Status:** ready-for-agent

- [ ] RPT-F01: trial balance, GL detail and journal listing, on demand; trial balance debits equal credits for any period
- [ ] RPT-F02: statement of financial position, income statement, cash flow and changes in equity, monthly, from GL balances by period
- [ ] RPT-F03: budget vs actual, monthly; the MFI uploads its budget (new table with `mfi_id`, RLS and RLS test; upload requires Idempotency-Key; invalid file returns problem+json with a stable code)
- [ ] RPT-F04: cash, bank and wallet balances and reconciliation status, daily
- [ ] Money as NUMERIC(18,2); posting date and accounting period kept separate in every figure
- [ ] All carry the §20 header, filters and XLSX/CSV/PDF export; golden-vector tests named after each RPT ID
