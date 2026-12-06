# compliance-reporting – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

None listed in §18.2. Every service still exposes `/events` (inbox endpoint for the relay) and health/readiness/metrics (NFR-OPS-001). Derive any further endpoints from SPEC.md and publish them before implementation.

## Events this package publishes

None in the §18.4 catalogue.

## Events this package consumes

| Event | Producer | Key payload |
|---|---|---|
| origination.ApplicationRefused | customer-origination | reason code, notice due |
| loan.LoanActivated | loan-servicing | principal, fees deducted, schedule ref |
| loan.RepaymentAllocated | loan-servicing | split, value date, balances |
| loan.InstalmentOverdue | loan-servicing | DPD, amount overdue |
| loan.LoanRestructured | loan-servicing | new schedule version |
| loan.LoanClassifiedMonthEnd | loan-servicing | class, outstanding |
| loan.LoanWrittenOff | loan-servicing | amounts |
| loan.LoanClosed | loan-servicing | outcome; payload gains performance summary (max DPD, late-instalment count) |
| loan.CollateralReleaseDue | loan-servicing | due date |
| collections.RecoveryNoticeIssued | collections | delivered on, eligible from |
| finance.MoneyPosted | finance | journal ref |
| finance.PeriodClosed | finance | period |
| finance.CapitalBreach / LiquidityBreach | finance | figures |

## Synchronous dependencies (calls out)

- integration-hub ports RegulatorySubmission, CreditBureauFile
- documents (return files, decision letters, board packs)
- rule-engine `POST /evaluate` (BR-CMP-*)
- reporting read replica (all reports read only from the reporting store, FR-SHR-110)
- Temporal (ReturnSubmission workflow)

## Contract additions from DECISIONS.md (binding)


### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| compliance.ComplaintOpened | collections, customer-origination, loan-servicing | complaint, member, loan, disputed amount | D-07, D-21 |
| compliance.ComplaintResolved | collections, customer-origination, loan-servicing | complaint, outcome | D-07, D-21 |
| compliance.ComplaintAcknowledged | notifications | complaint, acknowledgement number, SLA due | D-01 |
| compliance.ComplaintDecided | notifications | complaint, decision letter ref, BoT referral right | D-01 |
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| loan.CollateralReleased | loan-servicing | collateral, loan, released on | D-01 |
| loan.DeathRecorded | loan-servicing | loan, member, date, insured | D-10 |
| loan.LiabilityMovement | loan-servicing | liability type, movement (receive, refund, transfer, overpayment), amount, member, loan | D-08 |
| loan.RecoveryReceived | loan-servicing | loan, amount, value date | D-08 |
| loan.CollateralDisposalSettled | loan-servicing | collateral, proceeds, costs, applied to loan, refund to borrower | D-08 |
| loan.FeeWaived | loan-servicing | loan, fee type, amount, approver | D-08 |
| loan.InsuranceEnrolled | loan-servicing | loan, policy, cover, premium basis | D-13 |
| loan.InsuranceClaimOpened | loan-servicing | claim, loan, cause | D-13 |
| loan.InsuranceClaimDecided | loan-servicing | claim, decision, amount | D-13 |
| loan.InsuranceProceedsApplied | loan-servicing | claim, amount applied, surplus to estate | D-13 |
| hub.CrbDisputeReceived | integration-hub | bureau, dispute ref, subject | D-06 |
| hub.ComplaintReferralReceived | integration-hub | BoT ref, complainant, details | D-06 |
| hub.SubmissionAcknowledged | integration-hub | port, correlation id, ack ref | D-06 |
| hub.SubmissionRejected | integration-hub | port, correlation id, reason, rejection file ref | D-06 |
| institution.TaskDecided | institution-iam | task, business key, decision, approver, comment | D-24 |
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Additional synchronous calls

- institution-iam `POST /tasks` (return approval, D-24)
- row-level CDC from every service schema into the reporting database (D-09)

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/compliance-reporting/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
