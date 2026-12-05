# finance – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Chart of accounts, event-driven posting engine and posting rules, reconciliation against statements, provisioning, capital/liquidity monitoring, period close, other finance functions.

---

## 11. Finance & Accounting

Finance & Accounting turns confirmed business events into balanced
journals, keeps the general ledger, reconciles every cash, bank and
wallet account daily, computes provisions, monitors capital and
liquidity, and closes periods. It holds the receivable control balances;
Loan Servicing holds the contractual balance; the two reconcile daily.
Books are in TZS only.

### 11.1 Chart of accounts

- **FR-FIN-001** SMSS ships a Tier 2 chart-of-accounts template (assets,
  liabilities, equity, income, expense; 4-level hierarchy; account codes
  NNNN-NN). Each MFI may add sub-accounts but not delete template
  control accounts. Accounts carry type, normal balance,
  branch-dimension flag, control-account flag, and a regulatory mapping
  code for BoT returns (OI-04).

- **FR-FIN-002** Mandatory control accounts: loans receivable by class
  (current, especially mentioned, substandard, doubtful, loss), housing
  loans receivable, interest receivable, fees receivable, loan loss
  provision, written-off loans (memorandum), cash collateral liability,
  compulsory savings liability, overpayment liability, segregated
  collateral bank account, suspense (unidentified receipts), officer
  cash in transit, custody difference receivable, payout clearing per
  channel, collection clearing per channel.

- **FR-FIN-003** Branch is a dimension on every journal line.
  Inter-branch movements post through inter-branch accounts that net to
  zero at MFI level.

### 11.2 Posting engine

- **FR-FIN-010** Posting rules are data: event type + attributes
  (product, channel, component, fee type) → journal template (account
  selectors, debit/credit, amount expression). Rule changes are
  versioned and maker-checker.

- **FR-FIN-011** Every financially significant event creates one posting
  group: balanced lines (sum debits = sum credits, enforced by a
  database constraint), linked to source_event_id, value date, posting
  date, accounting period, branch. The pair (mfi_id, source_event_id,
  rule_id) is unique: a replayed event never posts twice.

- **FR-FIN-012** A posting failure (no rule, closed account, validation
  error) holds the event as pending_posting, alerts the finance lead,
  and never blocks or erases the customer transaction (process C, E1).
  Pending postings must be zero, or each approved and listed, before
  month-end close.

- **FR-FIN-013** Journals are immutable. Corrections are reversal + new
  journal under maker-checker, both linked.

- **FR-FIN-014** Manual journals: maker-checker, attachment required,
  restricted accounts list (control accounts cannot take manual entries
  without a second finance-lead approval).

### 11.3 Core posting rules

| Event                                | Debit                                                                   | Credit                                                                                                                              |
|--------------------------------------|-------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------|
| LoanActivated (mobile money payout)  | Loans receivable – current (gross principal)                            | Payout clearing – mobile money (net paid); Fee income – processing (upfront deducted fees); Cash collateral liability (if deducted) |
| Payout clearing settled on statement | Payout clearing – mobile money                                          | Bank / wallet account                                                                                                               |
| InterestAccrued (daily, non-Loss)    | Interest receivable                                                     | Interest income                                                                                                                     |
| FeeCharged (penalty, other)          | Fees receivable                                                         | Fee income – by type                                                                                                                |
| RepaymentAllocated                   | Collection clearing – channel (or Officer cash in transit for DFA cash) | Interest receivable; Fees receivable; Loans receivable (principal)                                                                  |
| PaymentReceived to overpayment       | Collection clearing                                                     | Overpayment liability                                                                                                               |
| CashHandedOver to branch             | Branch cash (vault)                                                     | Officer cash in transit                                                                                                             |
| Custody shortage                     | Custody difference receivable (or expense per policy)                   | Officer cash in transit                                                                                                             |
| Bank deposit reconciled              | Bank account                                                            | Branch cash / collection clearing                                                                                                   |
| Unidentified receipt                 | Bank / wallet                                                           | Suspense                                                                                                                            |
| Month-end provisioning               | Provision expense                                                       | Loan loss provision (increase), or reverse for decrease                                                                             |
| LoanWrittenOff                       | Loan loss provision                                                     | Loans receivable – loss; Interest receivable (if any)                                                                               |
| Recovery after write-off             | Collection clearing                                                     | Recovery income                                                                                                                     |
| Cash collateral received             | Segregated collateral bank                                              | Cash collateral liability                                                                                                           |
| Cash collateral refunded             | Cash collateral liability                                               | Segregated collateral bank (via payout clearing)                                                                                    |
| Reclassification at month-end        | Loans receivable – new class                                            | Loans receivable – old class                                                                                                        |

### 11.4 Reconciliation

- **FR-FIN-020** Statement import for each bank and wallet account: bank
  API where available, else MT940 / CSV / XLSX upload with per-bank
  mapping. Mobile money statements through provider APIs. Daily by 10:00
  EAT for the previous day **\[Default\]**. In this edition every
  statement is produced by SIM-MM or SIM-BANK from the simulator's own
  ledger, in the same formats (API for wallets; MT940 and CSV for
  banks), so reconciliation runs against an independent source
  (SIM-002).

- **FR-FIN-021** Auto-matching: exact on provider transaction ID; then
  amount + value date ± 1 day + reference fuzzy match. Matched pairs are
  locked; unmatched lines become reconciliation items with owner and
  ageing.

- **FR-FIN-022** Daily controls, each producing a pass/fail record: loan
  subledger vs GL loans receivable by class; interest receivable
  subledger vs GL; customer liabilities subledger vs GL liability;
  segregated collateral bank balance vs collateral liabilities; each
  bank and wallet book balance vs statement; officer custody vs cash in
  transit; suspense ageing.

- **FR-FIN-023** Critical breaks (process C, E2) block month-end close:
  loan subledger ≠ GL control; segregated bank ≠ customer liabilities;
  branch cash difference open under a provisional close. Other items may
  stay open only as approved items listed in the close pack.

### 11.5 Provisioning

- **FR-FIN-030** At month-end, after classification is frozen, Finance
  computes required provision per loan = outstanding principal (plus
  accrued interest receivable where the MFI policy includes it
  **\[Default\]**: principal only) × rate for its class (BR-LSV-007,
  housing per BR-LSV-008). Cash collateral is not deducted (OI-09). The
  journal posts the change from the previous month.

- **FR-FIN-031** MFIs may set higher rates per class; never lower.

### 11.6 Capital and liquidity monitoring

- **FR-FIN-040** Daily computation from the GL: core capital as defined
  in reg. 3 (paid-up shares, capital grants, reserves, retained earnings
  incl. current-year result); compare with minimum capital (BR-FIN-002).
  Alert at 110% **\[Default\]** of minimum and on breach.

- **FR-FIN-041** On breach, open a capital restoration plan case with a
  30-day deadline (BR-FIN-003), a plan template with quarterly capital
  targets (reg. 46(6)), and block dividend declarations (BR-FIN-005).

- **FR-FIN-042** Liquid assets ratio = (cash + bank balances excluding
  the segregated collateral account + eligible treasury bills and bonds)
  ÷ total assets. Alert below 6% **\[Default\]**; breach below 5%
  (BR-FIN-004). The segregated account is excluded because those funds
  cannot be used (reg. 23(2)) (OI-10).

### 11.7 Period close

- **FR-FIN-050** Month-end close is a Temporal workflow PeriodClose with
  checklist: all branch days closed or provisionally closed with no
  critical exception; DPD and classification frozen; accrual complete;
  provisioning posted; pending postings cleared or approved;
  reconciliations passed; trial balance balanced; finance lead approval
  with MFA. On completion emits PeriodClosed.

- **FR-FIN-051** A closed period accepts no postings. Late items post in
  the open period with their original value date (process C, E3).
  Reopening is not allowed; adjustments use a 13th adjustment period for
  the year-end audit only, with finance-lead and CEO approval.

- **FR-FIN-052** Year-end close moves income and expense to retained
  earnings and opens the new financial year on 1 January.

- **FR-FIN-053** Financial statements generated from the closed trial
  balance: statement of financial position, income statement, cash flow
  (indirect method), changes in equity, with notes data (portfolio by
  class, provisions movement). Exports for the external auditor in XLSX
  and PDF.

### 11.8 Other finance functions

- **FR-FIN-060** Expenses and other income can be recorded through
  simple vouchers (payee, account, branch, amount, tax lines,
  attachment, maker-checker) so small MFIs keep complete books in SMSS
  without another system.

- **FR-FIN-061** Borrowings and funding: register lenders, facilities,
  drawdowns, repayment schedules, interest accrual; feeds liquidity
  maturity reports. Foreign borrowing requires a BoT submission
  reference (FR-INS-013).

### 17.2 Entities by schema (extract: rows for this package)

| Schema (service) | Entity                                                                | Key columns                                                                                                                                       |
|------------------|-----------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------|
| finance          | gl_account, posting_rule                                              | code, type, control flag, bot_mapping_code                                                                                                        |
| finance          | journal, journal_line                                                 | source_event_id, rule_id, value_date, posting_date, period_id; lines debit/credit, account, branch                                                |
| finance          | period, close_run                                                     | year, month, status, checklist jsonb                                                                                                              |
| finance          | bank_account, statement_line, recon_match, recon_item                 | provider_txn_id, amount, matched_to                                                                                                               |
| finance          | provision_run, capital_snapshot, liquidity_snapshot                   | as-of, figures, rule versions                                                                                                                     |
