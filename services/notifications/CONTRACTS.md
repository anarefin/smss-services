# notifications – interface contracts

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
| loan.FeeCharged | loan-servicing | fee type, amount |
| loan.RepaymentAllocated | loan-servicing | split, value date, balances |
| loan.RepaymentReversed | loan-servicing | original event |
| loan.LoanClosed | loan-servicing | outcome; payload gains performance summary (max DPD, late-instalment count) |
| collections.RecoveryNoticeIssued | collections | delivered on, eligible from |
| finance.CapitalBreach / LiquidityBreach | finance | figures |
| compliance.ReturnReady / ReturnSubmitted / FileRejected | compliance | obligation, status |

## Synchronous dependencies (calls out)

- integration-hub ports Sms, Email
- customer-origination (member language, phone, marketing consent)

## Contract additions from DECISIONS.md (binding)


### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| customer.MemberRegistered | customer-origination | member, language, branch, officer | D-01, D-12 |
| customer.MemberDeceased | customer-origination | member, date of death, certificate doc ref | D-10 |
| origination.ApplicationReceived | customer-origination | application, member, channel | D-01 |
| loan.InstalmentDueSoon | loan-servicing | loan, due date, amount due | D-01 |
| loan.StatementGenerated | loan-servicing | loan, month, document ref, balance | D-01 |
| loan.CollateralReleased | loan-servicing | collateral, loan, released on | D-01 |
| loan.DeathRecorded | loan-servicing | loan, member, date, insured | D-10 |
| loan.InsuranceClaimOpened | loan-servicing | claim, loan, cause | D-13 |
| loan.InsuranceClaimDecided | loan-servicing | claim, decision, amount | D-13 |
| compliance.ComplaintAcknowledged | compliance-reporting | complaint, acknowledgement number, SLA due | D-01 |
| compliance.ComplaintDecided | compliance-reporting | complaint, decision letter ref, BoT referral right | D-01 |
| hub.SmsDeliveryReport | integration-hub | message id, final status, delivered at | D-06 |
| origination.LoanApproved | customer-origination | existing payload | D-01 |
| origination.PayoutConfirmed | customer-origination | payload gains beneficiary name and MSISDN/account | D-02 |
| collections.PaymentReceived | collections | payload gains payer identity | D-01, D-02, D-08 |
| loan.InstalmentOverdue | loan-servicing | existing payload | D-01 |
| customer.MemberReady | customer-origination | existing payload | D-12 |
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/notifications/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
