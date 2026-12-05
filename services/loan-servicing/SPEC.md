# loan-servicing – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** The authoritative loan account: activation, schedules, accrual, allocation, arrears/classification, reschedule/restructure, write-off, statements, closure, collateral, customer liabilities, death events; optional loan-insurance feature (feature flag).

---

## 9. Loan Servicing & Collateral

Loan Servicing holds the one authoritative loan account: contractual
balance, schedule, accruals, allocations, arrears, classification,
collateral and customer liabilities. No other service changes a loan
balance. Calculations are specified in section 15; this section states
behaviour.

### 9.1 Activation and schedule

- **FR-LSV-001** On PayoutConfirmed, the loan is activated with
  disbursement date = payout value date. The schedule is generated from
  that date (not the approval date), using the product version and
  approved terms. If the payout date differs from the date assumed in
  the KFS by more than 7 days **\[Default\]**, the first instalment date
  shifts and a revised schedule is sent to the borrower by SMS and
  printed at next visit; total cost cannot exceed the disclosed total.

- **FR-LSV-002** Emits LoanActivated (to Finance for the disbursement
  journal, to Collections for due lists, to Notifications).

- **FR-LSV-003** Each schedule line holds: number, due date, principal
  due, interest due, fees due, total due, and running paid amounts per
  component, paid date, status (future, due, paid, partially_paid,
  overdue, waived).

- **FR-LSV-004** Schedules are immutable once generated. Changes create
  a new schedule version linked to the cause (reschedule, restructure,
  back-dated payment recalculation) and the old version is kept.

### 9.2 Accrual and charges

- **FR-LSV-010** Interest accrues daily on outstanding principal
  (reducing balance). A nightly job posts daily accrual per loan for
  Finance (as one aggregated InterestAccrued event per branch per day
  with loan-level detail). Accrual stops when the loan is classified
  Loss or written off **\[Default\]**; interest then is recognised on
  cash basis (OI-07).

- **FR-LSV-011** Late penalties are charged only as stated in the
  agreement (BR-COL-002), after the product grace days, and capped.
  Penalty charges are a separate component and allocated with fees.

- **FR-LSV-012** Fee waivers and interest waivers are maker-checker,
  coded by reason, and never reduce principal.

### 9.3 Repayment allocation

- **FR-LSV-020** On PaymentReceived (validated by Collections), Loan
  Servicing allocates in strict order: overdue interest, overdue fees
  and penalties, overdue principal (oldest instalment first), then
  current-due components in the same order, then future principal as
  prepayment (BR-LSV-002).

- **FR-LSV-021** Value date of the payment is the date it was made
  (BR-LSV-001). If value date is earlier than the last processed date
  (late sync, item after close), the loan is recalculated from the value
  date: interest, penalties and arrears re-run; penalties that would not
  have arisen are reversed. A late sync alone never creates arrears.

- **FR-LSV-022** Partial payment: allocated as far as it goes;
  instalment stays partially paid.

- **FR-LSV-023** Excess over total outstanding is not applied to income;
  it becomes a customer liability overpayment and is refunded per MFI
  policy (process B, E2) through a payout transaction.

- **FR-LSV-024** Prepayment (part): by default reduces remaining
  instalment amounts, keeping the maturity date; product can be set to
  shorten tenor instead. No prepayment penalty (BR-LSV-003; LC-02).

- **FR-LSV-025** Payoff quote available at any time via web, DFA and
  API: principal outstanding + interest accrued to quote date + due fees
  and penalties, valid until a stated date. No interest for the
  remaining term.

- **FR-LSV-026** Each allocation emits RepaymentAllocated with component
  split, value date and loan state after.

- **FR-LSV-027** Reversal of a payment (bounced bank deposit, provider
  reversal, proven error) is maker-checker, recomputes the loan from the
  payment's value date, and emits RepaymentReversed. A valid receipt is
  never reversed for a cash custody shortage (process B, E3).

### 9.4 Arrears, classification and group default

- **FR-LSV-030** Days past due (DPD) are counted from the due date of
  the oldest unpaid instalment, recalculated daily at end of day
  (section 15.4). Missed interest-only instalments put the whole loan in
  arrears (BR-LSV-005).

- **FR-LSV-031** When DPD first becomes 1, emit InstalmentOverdue to
  Collections and Compliance. This starts follow-up, not recovery.

- **FR-LSV-032** Classification is computed daily for monitoring and
  frozen at each month-end as the official classification for
  provisioning and returns (BR-LSV-006, BR-LSV-008). Classification
  history is kept per loan per month.

- **FR-LSV-033** Group loans: if any member is past due and the group
  has not covered the amount by the end of the grace window
  (configurable, default same day as meeting **\[Default\]**), all
  member loans in the group are flagged group_default and treated as
  past due (BR-LSV-004).

- **FR-LSV-034** When arrears are fully paid, the loan returns to active
  and normal collection.

### 9.5 Rescheduling and restructuring

- **FR-LSV-040** Reschedule: change of due dates only (for example
  meeting day change) without change to amounts or total cost;
  branch-manager approval.

- **FR-LSV-041** Restructure: change of instalment amount or tenor for a
  borrower in cash-flow difficulty (reg. 43), only against
  lending-policy criteria; maker-checker at the level the policy sets.
  Records: original contract, reason, revised schedule, effective date,
  borrower's signed agreement, accounting effect. The loan carries
  restructured = true and a restructure count for reporting.

- **FR-LSV-042** Classification after restructure does not improve at
  once: it stays at the pre-restructure class until 3 consecutive
  instalments are paid on time **\[Default\]** (OI-08).

- **FR-LSV-043** Refinancing (new loan to pay off old) is a new
  origination whose payout settles the old loan internally; both are
  linked.

### 9.6 Write-off and recovery

- **FR-LSV-050** Write-off is proposed by the branch, approved per
  lending-policy levels (reg. 37(2)(p)) under maker-checker, and only
  for loans in Loss or with a documented reason (death without
  insurance, fraud). The full provision must already exist; if not,
  Finance tops it up first.

- **FR-LSV-051** A written-off loan keeps its contractual balance off
  balance sheet for recovery. Recoveries after write-off are allocated
  in the same order and posted as recovery income.

- **FR-LSV-052** Treatment of cash collateral on a written-off loan is
  held until counsel answers LC-04; until then the system blocks
  applying cash collateral to any loan and flags the liability for
  manual decision.

### 9.7 Statements, settlement and closure

- **FR-LSV-060** Monthly statement for every active loan (BR-LSV-011):
  opening balance, payments with dates, allocation, charges, closing
  balance, next due, arrears, contact for complaints. Delivered by SMS
  summary and available as PDF on request; free of charge.

- **FR-LSV-061** Closing statement and settlement declaration on full
  settlement, with every FCP reg. 29(2) field, signed by an authorised
  representative (named role per MFI) and logged as issued.

- **FR-LSV-062** Closure outcomes: settled, settled_early, written_off,
  cancelled, refinanced, deceased_settled_by_insurance. Each outcome
  emits LoanClosed with outcome. Zero balance is verified for settled
  outcomes.

- **FR-LSV-063** On settlement, refund of cash collateral and compulsory
  savings is triggered (payout transaction from the segregated account)
  and collateral release starts a 30-day deadline task (BR-LSV-013).
  Overdue release tasks escalate at day 20 and day 30 and appear in
  conduct monitoring.

### 9.8 Collateral register and customer liabilities

- **FR-LSV-070** Collateral register (reg. 41(2)): type (land title,
  motor vehicle, household goods, business equipment, livestock, salary
  assignment, guarantee, cash collateral), description, identifiers
  (title number, registration number, serial), owner, location,
  valuation (date, valuer, market value, forced sale value), insurance,
  documents held and where, status (offered, pledged, released,
  under_disposal, disposed).

- **FR-LSV-071** Disposal workflow enforces reg. 41: demand notice
  issued and dated; 60-day lock for mortgaged property or the
  agreement's notice period otherwise; independent registered valuer
  appointed; auction results recorded; sale below forced sale value
  blocked in the first two auctions; proceeds applied to the loan, then
  costs, balance refunded to borrower (BR-LSV-014).

- **FR-LSV-072** Customer liability accounts per member for cash
  collateral, cash guarantee, loan insurance guarantee and compulsory
  savings. Movements: receive, refund, transfer between loans of the
  same member (with consent), apply (blocked by LC-04). Balances must
  reconcile daily to the segregated bank account (BR-LSV-010;
  FR-FIN-022).

- **FR-LSV-073** Individual money lender MFIs cannot create these
  liability accounts (reg. 23(3)).

### 9.9 Death and insurance events

- **FR-LSV-080** Recording a borrower's death (with certificate) freezes
  penalties and collection contact, flags the loan, and, where the
  insurance module is on, opens a claim (section 13.9). Settlement by
  claim proceeds closes the loan as deceased_settled_by_insurance; any
  surplus is paid to the estate.

### 16.2 Loan account (Loan Servicing)

| From                            | Command or trigger                        | To                             | Notes                                            |
|---------------------------------|-------------------------------------------|--------------------------------|--------------------------------------------------|
| —                               | PayoutConfirmed                           | active                         | Schedule from payout date                        |
| active                          | DPD ≥ 1 (EOD)                             | in_arrears                     | Emits InstalmentOverdue                          |
| in_arrears                      | arrears cleared                           | active                         |                                                  |
| active, in_arrears              | restructure approved                      | same state + restructured flag | New schedule version                             |
| in_arrears                      | recovery notice expired + recovery action | in_recovery                    | After 14-day notice                              |
| in_recovery                     | arrears cleared                           | active                         |                                                  |
| in_arrears, in_recovery         | write-off approved                        | written_off                    | Off-balance; recovery continues                  |
| active, in_arrears, in_recovery | balance zero                              | closed_settled                 | Settlement declaration; collateral release clock |
| written_off                     | recovered in full                         | closed_written_off_recovered   |                                                  |
| any open                        | death recorded                            | same state + deceased flag     | Penalties stop; claim opened if insured          |
| any open                        | refinance payout                          | closed_refinanced              | Linked to new loan                               |
| active                          | payout reversal (maker-checker)           | cancelled                      | No balance remains                               |

Classification (current, especially_mentioned, substandard, doubtful,
loss) is an attribute recalculated daily and frozen monthly, not a
state.

<img src="media/image1.png" style="width:6in;height:3.76786in"
alt="loan account lifecycle · 8 states" />

loan account lifecycle · 8 states

Arrears and recovery both return to active once cleared; every open
state can close as settled when the balance reaches zero. Refinancing
and death flags are omitted from the drawing for clarity (see table).

### 16.5 Branch day, return, complaint (extract: rows for this package)

| Entity            | States in order                                                                                            | Key guards                                                                      |
|-------------------|------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------|
| Collateral        | offered → pledged → released or under_disposal → disposed                                                  | Disposal only per reg. 41                                                       |

### 13.9 Loan insurance (optional module)

Switched on per MFI and per product. Pending BRD confirmation of scope
(OI-15). The MFI acts as agent of a licensed insurer (reg. 21(g)). In
this edition the insurer is SIM-INS.

- **FR-SHR-100** Insurer and policy setup: insurer, master policy
  number, cover type (credit-life, credit-life + disability), premium
  basis (% of principal, upfront or per instalment), cover term rules,
  commission rate.

- **FR-SHR-101** Enrolment at payout; premium collected and posted to an
  insurer payable; monthly bordereau file to the insurer (SIM-INS);
  premium remittance tracked.

- **FR-SHR-102** Claims: notification, documents, status, insurer
  decision, proceeds receipt applied to the loan, surplus to estate.
  Claim ageing reported. In this edition insurer decisions come from the
  SIM-INS console and proceeds arrive through SIM-BANK.

- **FR-SHR-103** Premium and cover appear in KFS and agreement; a
  mandatory insurance premium counts in the EAR.

### 17.2 Entities by schema (extract: rows for this package)

| Schema (service) | Entity                                                                | Key columns                                                                                                                                       |
|------------------|-----------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------|
| loan             | loan                                                                  | loan_no, member_id, application_id, product_version_id, principal, rate, disbursed_on, maturity_on, status, class_daily, dpd, restructured, flags |
| loan             | schedule_version, schedule_line                                       | version_no, cause, line_no, due_on, principal_due, interest_due, fees_due, paid components, status                                                |
| loan             | loan_txn                                                              | type (disbursement, accrual, charge, allocation, waiver, reversal, write_off, recovery), value_date, amounts by component, source_event_id        |
| loan             | loan_month_snapshot                                                   | month, outstanding by component, dpd, class, provision_rate                                                                                       |
| loan             | collateral, collateral_valuation, collateral_disposal                 | type, identifiers, values, status, notice dates                                                                                                   |
| loan             | customer_liability, liability_txn                                     | type, member_id, loan_id, balance                                                                                                                 |
