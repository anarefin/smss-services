# migration-service – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Standalone service with its own staging schema (D-18): bilingual XLSX/CSV load templates, history and balance loan-load modes via smss-loan-math, validation report, book rebuilding with evidence, balance-confirmation SMS, cutover runbook.

---

## 23. Data migration and MFI go-live

Most Tier 2 providers will migrate from spreadsheets, paper ledgers or
small local systems. Migration therefore includes rebuilding a
trustworthy opening position where the books are unreliable, with every
adjustment documented. No MFI goes live without a signed opening-balance
certificate (FR-PLT-021).

### 23.1 Migration toolkit

- **FR-MIG-001** Standard XLSX/CSV load templates with a data dictionary
  in Kiswahili and English: branches, centres, staff, members, groups,
  group memberships, guarantors, active loans (terms + schedule +
  payments to date, or terms + outstanding by component as at cutover),
  collateral, customer liabilities, GL opening trial balance, bank
  accounts.

- **FR-MIG-002** Two loan-load modes: **history mode** (full
  disbursement and payment history replayed through smss-loan-math,
  preferred) and **balance mode** (outstanding principal, interest due,
  fees due, arrears per instalment as at cutover, with the remaining
  schedule).

- **FR-MIG-003** Loads go to a staging schema; nothing reaches live
  schemas until validation is clean and the MFI approves.

### 23.2 Validation rules

| Check           | Rule                                                                                                                            | On failure                                                          |
|-----------------|---------------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------|
| Identity        | NIDA format; duplicates within MFI                                                                                              | Fix or mark kyc_pending (member cannot borrow again until verified) |
| Loan arithmetic | Disbursed − principal paid = principal outstanding; schedule sums to contract                                                   | Reject row                                                          |
| Interest method | Flat-rate legacy loans: kept on their contractual terms to maturity, flagged legacy_flat (BR-MEM-005; LC-03); no new flat loans | Flag                                                                |
| DPD             | Recomputed from migrated schedule vs payments; compared with source arrears                                                     | Report differences                                                  |
| Liabilities     | Sum of cash collateral and compulsory savings = segregated bank balance                                                         | Block certification (FR-PLT-020)                                    |
| GL tie-out      | Loan subledger by class = GL control; TB balances                                                                               | Block certification                                                 |
| Counts          | Members, active loans, total portfolio = MFI's own figures                                                                      | Explain every difference                                            |

### 23.3 Rebuilding unreliable books

- **FR-MIG-010** Where the MFI's ledger cannot be trusted, the opening
  position is rebuilt from loan registers, borrower passbooks or
  confirmations, cash counts and bank statements. Each adjustment is
  recorded with evidence and reason; adjustments above a materiality
  threshold (default 1% of portfolio or TZS 1,000,000, whichever is
  lower **\[Default\]**) need independent review by someone outside the
  MFI's finance team.

- **FR-MIG-011** Borrower balance confirmation: optional SMS to each
  migrated borrower stating balance and next due, with a reply keyword
  to dispute; disputes become complaint cases.

### 23.4 Cutover

1.  Freeze source system at close of business on cutover date.

2.  Final extract and load into staging; validation report.

3.  Reconciliation and opening-balance certificate signed by the finance
    lead.

4.  Promote staging to live; open first branch day; DFA devices perform
    first full sync.

5.  Hypercare for 2 weeks **\[Default\]**: daily reconciliation review
    with SSE, issue log, daily stand-up with the MFI.

A dress rehearsal on a full copy of the data is mandatory before
cutover; its validation report must have no unexplained difference.
