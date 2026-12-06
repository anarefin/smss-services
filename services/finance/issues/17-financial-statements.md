# 17: Financial statements and auditor exports

**Requirements:** FR-FIN-053

**What to build:** From a closed trial balance, finance generates the statement of financial position, income statement, cash flow (indirect method) and changes in equity. Notes data covers portfolio by class and provisions movement. Finance exports them for the external auditor as XLSX, and as PDF rendered and stored through documents.

**Blocked by:** #15 PeriodClose workflow and closed-period rules; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] FR-FIN-053: Statements are generated only from a closed period's trial balance; an open period is refused with problem+json
- [ ] FR-FIN-053: The statement of financial position balances; the cash flow (indirect method) reconciles opening to closing cash; golden-vector test on a fixed ledger
- [ ] FR-FIN-053: Notes include portfolio by class and provisions movement
- [ ] FR-FIN-053: XLSX and PDF exports are produced; the PDF is stored via documents and the export writes an audit record
- [ ] Tests named after FR-FIN-053; ≥90 % line coverage on the service package
