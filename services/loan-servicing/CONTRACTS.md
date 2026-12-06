# loan-servicing – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| GET /loans/{id}, GET /loans/{id}/schedule, GET /loans/{id}/transactions | Loan view |
| GET /loans/{id}/payoff-quote?date= | Payoff |
| POST /loans/{id}:reschedule, :restructure, :write-off, :waive | Maker-checker commands |
| GET /loans/{id}/statements?month=, POST /loans/{id}/settlement-declaration | Statements |
| POST /collateral, POST /collateral/{id}/disposal | Collateral |

Base path: `/api/loan-servicing/v1/...`. The SRS lists **key** endpoints only; derive the rest from SPEC.md and publish the full OpenAPI 3.1 file at `services/loan-servicing/contracts/openapi.yaml` before implementation.

## Events this package publishes

| Event | Consumers | Key payload |
|---|---|---|
| loan.LoanActivated | finance, collections, notifications, compliance-reporting, customer-origination *(+D-12)* | principal, fees deducted, schedule ref |
| loan.InterestAccrued | finance | branch, date, totals, loan detail ref |
| loan.FeeCharged | finance, notifications | fee type, amount |
| loan.RepaymentAllocated | finance, compliance-reporting, notifications, aml, collections *(+D-07)* | split, value date, balances |
| loan.RepaymentReversed | finance, notifications, collections *(+D-07)* | original event |
| loan.InstalmentOverdue | collections, compliance-reporting, notifications *(+D-01)* | DPD, amount overdue |
| loan.ArrearsCleared | collections |  |
| loan.LoanRestructured | finance, compliance-reporting, collections | new schedule version |
| loan.LoanClassifiedMonthEnd | finance, compliance-reporting | class, outstanding |
| loan.LoanWrittenOff | finance, compliance-reporting, collections | amounts |
| loan.LoanClosed | finance, customer-origination, compliance-reporting, notifications, collections *(+D-07, D-21)* | outcome; payload gains performance summary (max DPD, late-instalment count) |
| loan.CollateralReleaseDue | collections, compliance-reporting | due date |

Publish one JSON Schema per event at `services/loan-servicing/contracts/events/` using the §18.3 envelope.

## Events this package consumes

| Event | Producer | Key payload |
|---|---|---|
| customer.ProductVersionApproved | customer-origination | product version |
| origination.PayoutConfirmed | customer-origination | ptx_id, value date, evidence; payload gains beneficiary name and MSISDN/account |
| collections.PaymentReceived | collections | receipt, channel, value date; payload gains payer identity |

## Synchronous dependencies (calls out)

- rule-engine `POST /evaluate`
- smss-loan-math (all calculations)
- documents (statements, settlement declaration, notices)
- payment-tracker (collateral_refund and overpayment_refund payments)
- integration-hub port Insurance (optional module: bordereau, claims)
- institution-iam (business calendar for due-date rolling)

## Contract additions from DECISIONS.md (binding)

### APIs you now also provide

| Method and path | Purpose | Called by | Decision |
|---|---|---|---|
| POST /imports/{entity}?mode=dry-run|commit | Bulk import of loans (history or balance mode), collateral, liabilities | migration-service | D-18 |

### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| loan.InstalmentDueSoon | notifications | loan, due date, amount due | D-01 |
| loan.StatementGenerated | notifications | loan, month, document ref, balance | D-01 |
| loan.CollateralReleased | notifications, compliance-reporting | collateral, loan, released on | D-01 |
| loan.DuePositionCalculated | collections | branch, business date, per-loan due today / arrears / payoff / last payment / next 7 days / flags | D-07, D-12 |
| loan.DeathRecorded | collections, notifications, compliance-reporting | loan, member, date, insured | D-10 |
| loan.LiabilityMovement | finance, compliance-reporting | liability type, movement (receive, refund, transfer, overpayment), amount, member, loan | D-08 |
| loan.RecoveryReceived | finance, compliance-reporting | loan, amount, value date | D-08 |
| loan.CollateralDisposalSettled | finance, compliance-reporting | collateral, proceeds, costs, applied to loan, refund to borrower | D-08 |
| loan.FeeWaived | finance, compliance-reporting | loan, fee type, amount, approver | D-08 |
| loan.InsuranceEnrolled | finance, compliance-reporting | loan, policy, cover, premium basis | D-13 |
| loan.InsurancePremiumCharged | finance | loan, premium amount, insurer | D-13 |
| loan.InsurancePremiumRemitted | finance | insurer, period, amount, bordereau ref | D-13 |
| loan.InsuranceClaimOpened | compliance-reporting, notifications | claim, loan, cause | D-13 |
| loan.InsuranceClaimDecided | compliance-reporting, notifications, finance | claim, decision, amount | D-13 |
| loan.InsuranceProceedsApplied | finance, compliance-reporting | claim, amount applied, surplus to estate | D-13 |
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| customer.GroupChanged | customer-origination | group, centre, memberships, joint liability | D-12 |
| customer.MemberDeceased | customer-origination | member, date of death, certificate doc ref | D-10 |
| compliance.ComplaintOpened | compliance-reporting | complaint, member, loan, disputed amount | D-07, D-21 |
| compliance.ComplaintResolved | compliance-reporting | complaint, outcome | D-07, D-21 |
| payments.PaymentSettled | payment-tracker | ptx_id, purpose, amount, evidence source, value date | D-08 |
| payments.PaymentReversed | payment-tracker | ptx_id, purpose, reversal evidence | D-08 |
| hub.SubmissionAcknowledged | integration-hub | port, correlation id, ack ref | D-06 |
| hub.SubmissionRejected | integration-hub | port, correlation id, reason, rejection file ref | D-06 |
| hub.ClaimDecisionReceived | integration-hub | insurer, claim ref, decision, amount | D-06, D-13 |
| institution.PortfolioTransferred | institution-iam | transfer id, centres, from/to officer and branch, effective date | D-22 |
| institution.TaskDecided | institution-iam | task, business key, decision, approver, comment | D-24 |
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Additional synchronous calls

- institution-iam `POST /tasks` (D-24) and `POST /portfolio-transfers/{id}:ack` (D-22)

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/loan-servicing/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
