# collections – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| GET /due-lists?officer=&date= | Due lists |
| POST /receipts, POST /receipts/{id}:reverse | Branch receipts |
| POST /dfa/sync/push, GET /dfa/sync/pull?cursors= | DFA sync |
| POST /handovers, POST /followups/{id}/contacts, POST /recovery-notices | Field operations |
| ~~POST /webhooks/{provider} (hub only)~~ withdrawn by D-05; inbound money arrives as payments.InboundPaymentRecorded | Inbound provider callbacks, routed by account |

Base path: `/api/collections/v1/...`. The SRS lists **key** endpoints only; derive the rest from SPEC.md and publish the full OpenAPI 3.1 file at `services/collections/contracts/openapi.yaml` before implementation.

## Events this package publishes

| Event | Consumers | Key payload |
|---|---|---|
| collections.PaymentReceived | loan-servicing, aml, notifications, finance *(+D-01, D-02, D-08)* | receipt, channel, value date; payload gains payer identity |
| collections.CashHandedOver | finance | officer, amount, deposit ref |
| collections.CustodyDifference | finance, exceptions-recon | amount, officer |
| collections.RecoveryNoticeIssued | compliance-reporting, notifications | delivered on, eligible from |

Publish one JSON Schema per event at `services/collections/contracts/events/` using the §18.3 envelope.

## Events this package consumes

| Event | Producer | Key payload |
|---|---|---|
| institution.BranchDayOpened / Closed / ProvisionallyClosed | institution-iam | branch, date, exceptions |
| customer.MemberReady | customer-origination | member, kyc ref |
| customer.ProductVersionApproved | customer-origination | product version |
| loan.LoanActivated | loan-servicing | principal, fees deducted, schedule ref |
| loan.InstalmentOverdue | loan-servicing | DPD, amount overdue |
| loan.ArrearsCleared | loan-servicing |  |
| loan.LoanRestructured | loan-servicing | new schedule version |
| loan.LoanWrittenOff | loan-servicing | amounts |
| loan.CollateralReleaseDue | loan-servicing | due date |

## Synchronous dependencies (calls out)

- rule-engine `POST /evaluate` (BR-COL-*)
- loan-servicing (loan view, payoff for DFA pull)
- owning-domain APIs when applying DFA commands: customer-origination, compliance-reporting (complaints), collections itself
- payment-tracker (collection direction)
- integration-hub port Collection (USSD push); inbound money now arrives as payments.InboundPaymentRecorded (D-05)
- documents (recovery notice letters)
- institution-iam (branch-day status, officer/centre assignment, device binding with Keycloak)

## Contract additions from DECISIONS.md (binding)

### APIs you now also provide

| Method and path | Purpose | Called by | Decision |
|---|---|---|---|
| GET /branch-days/{branchId}/{date}/close-readiness | Close-check data for branch-day close | institution-iam | D-20 |
| GET /officers/{id}/pending-sync | Whether an officer's device has unsynced items | institution-iam | D-22 |

### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| collections.ReceiptSuspended | finance | receipt, amount, channel, value date | D-08 |
| collections.SuspenseResolved | finance | receipt, linked loan, approver | D-08 |
| collections.SuspenseRefunded | finance | receipt, refund ptx_id | D-08 |
| collections.BankDepositRecorded | finance | branch, officer, amount, deposit slip ref | D-08 |
| collections.AttendanceSummarised | customer-origination | member, month, meetings held, attended | D-21 |
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| customer.MemberRegistered | customer-origination | member, language, branch, officer | D-01, D-12 |
| customer.MemberUpdated | customer-origination | member, changed fields (non-sensitive), version | D-12 |
| customer.GroupChanged | customer-origination | group, centre, memberships, joint liability | D-12 |
| customer.MemberDeceased | customer-origination | member, date of death, certificate doc ref | D-10 |
| loan.DuePositionCalculated | loan-servicing | branch, business date, per-loan due today / arrears / payoff / last payment / next 7 days / flags | D-07, D-12 |
| loan.DeathRecorded | loan-servicing | loan, member, date, insured | D-10 |
| compliance.ComplaintOpened | compliance-reporting | complaint, member, loan, disputed amount | D-07, D-21 |
| compliance.ComplaintResolved | compliance-reporting | complaint, outcome | D-07, D-21 |
| payments.InboundPaymentRecorded | payment-tracker | ptx_id, provider txn id, receiving account, payer, amount, value date | D-05 |
| payments.PaymentSettled | payment-tracker | ptx_id, purpose, amount, evidence source, value date | D-08 |
| payments.PaymentReversed | payment-tracker | ptx_id, purpose, reversal evidence | D-08 |
| institution.DeviceEnrolled | institution-iam | device, user, public key, app version | D-11 |
| institution.DeviceBlocked | institution-iam | device, reason, blocked at | D-11 |
| institution.CentreChanged | institution-iam | centre, branch, officer, meeting schedule | D-12 |
| institution.PortfolioTransferred | institution-iam | transfer id, centres, from/to officer and branch, effective date | D-22 |
| institution.TaskDecided | institution-iam | task, business key, decision, approver, comment | D-24 |
| rule.RuleVersionApproved | rule-engine | rule key, version, effective from | D-12 |
| documents.TemplatePublished | documents | template, language, version | D-12 |
| loan.RepaymentAllocated | loan-servicing | existing payload | D-07 |
| loan.RepaymentReversed | loan-servicing | existing payload | D-07 |
| loan.LoanClosed | loan-servicing | payload gains performance summary (max DPD, late-instalment count) | D-07, D-21 |
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Additional synchronous calls

- institution-iam `POST /tasks` (D-24) and `POST /portfolio-transfers/{id}:ack` (D-22)

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/collections/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
