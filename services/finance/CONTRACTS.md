# finance – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| GET /gl/trial-balance?period=, POST /journals (manual), POST /statements:import | Ledger |
| POST /periods/{id}:close | Start PeriodClose |

Base path: `/api/finance/v1/...`. The SRS lists **key** endpoints only; derive the rest from SPEC.md and publish the full OpenAPI 3.1 file at `services/finance/contracts/openapi.yaml` before implementation.

## Events this package publishes

| Event | Consumers | Key payload |
|---|---|---|
| finance.MoneyPosted | compliance-reporting | journal ref |
| finance.PeriodClosed | compliance-reporting | period |
| finance.CapitalBreach / LiquidityBreach | compliance-reporting, notifications | figures |

Publish one JSON Schema per event at `services/finance/contracts/events/` using the §18.3 envelope.

## Events this package consumes

| Event | Producer | Key payload |
|---|---|---|
| institution.BranchDayOpened / Closed / ProvisionallyClosed | institution-iam | branch, date, exceptions |
| customer.ProductVersionApproved | customer-origination | product version |
| loan.LoanActivated | loan-servicing | principal, fees deducted, schedule ref |
| loan.InterestAccrued | loan-servicing | branch, date, totals, loan detail ref |
| loan.FeeCharged | loan-servicing | fee type, amount |
| loan.RepaymentAllocated | loan-servicing | split, value date, balances |
| loan.RepaymentReversed | loan-servicing | original event |
| loan.LoanRestructured | loan-servicing | new schedule version |
| loan.LoanClassifiedMonthEnd | loan-servicing | class, outstanding |
| loan.LoanWrittenOff | loan-servicing | amounts |
| loan.LoanClosed | loan-servicing | outcome; payload gains performance summary (max DPD, late-instalment count) |
| collections.CashHandedOver | collections | officer, amount, deposit ref |
| collections.CustodyDifference | collections | amount, officer |
| payments.AttemptStateChanged | payment-tracker | ptx, attempt, state |

## Synchronous dependencies (calls out)

- rule-engine `POST /evaluate` (BR-FIN-*, BR-LSV-007, BR-LSV-010)
- integration-hub port StatementFetch
- smss-loan-math (capital and liquidity, 15.8)
- documents (financial statements, period-close packs)
- Temporal (PeriodClose workflow)

## Contract additions from DECISIONS.md (binding)

### APIs you now also provide

| Method and path | Purpose | Called by | Decision |
|---|---|---|---|
| POST /imports/{entity}?mode=dry-run|commit | Opening trial balance, bank accounts | migration-service | D-18 |

### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| loan.LiabilityMovement | loan-servicing | liability type, movement (receive, refund, transfer, overpayment), amount, member, loan | D-08 |
| loan.RecoveryReceived | loan-servicing | loan, amount, value date | D-08 |
| loan.CollateralDisposalSettled | loan-servicing | collateral, proceeds, costs, applied to loan, refund to borrower | D-08 |
| loan.FeeWaived | loan-servicing | loan, fee type, amount, approver | D-08 |
| loan.InsuranceEnrolled | loan-servicing | loan, policy, cover, premium basis | D-13 |
| loan.InsurancePremiumCharged | loan-servicing | loan, premium amount, insurer | D-13 |
| loan.InsurancePremiumRemitted | loan-servicing | insurer, period, amount, bordereau ref | D-13 |
| loan.InsuranceClaimDecided | loan-servicing | claim, decision, amount | D-13 |
| loan.InsuranceProceedsApplied | loan-servicing | claim, amount applied, surplus to estate | D-13 |
| collections.ReceiptSuspended | collections | receipt, amount, channel, value date | D-08 |
| collections.SuspenseResolved | collections | receipt, linked loan, approver | D-08 |
| collections.SuspenseRefunded | collections | receipt, refund ptx_id | D-08 |
| collections.BankDepositRecorded | collections | branch, officer, amount, deposit slip ref | D-08 |
| payments.PaymentSettled | payment-tracker | ptx_id, purpose, amount, evidence source, value date | D-08 |
| payments.PaymentReversed | payment-tracker | ptx_id, purpose, reversal evidence | D-08 |
| institution.TaskDecided | institution-iam | task, business key, decision, approver, comment | D-24 |
| exceptions.StatusChanged | exceptions-recon | exception, status, severity, blocks close | D-04 |
| collections.PaymentReceived | collections | payload gains payer identity | D-01, D-02, D-08 |

### Additional synchronous calls

- institution-iam `POST /tasks` (manual journals, period close approvals, D-24)

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/finance/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
