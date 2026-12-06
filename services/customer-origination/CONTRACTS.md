# customer-origination – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| POST /members, GET /members/{id}, POST /members/{id}/kyc/nida-verify | Register and verify member |
| POST /members/{id}/consents | Record consent |
| POST /groups, POST /groups/{id}/members | Groups |
| GET /products, POST /products/{id}/versions | Products (admin) |
| POST /applications, POST /applications/{id}:submit, :recommend, :approve, :refuse | Application lifecycle |
| POST /applications/{id}/crb-enquiries | CRB enquiry via hub |
| POST /applications/{id}/documents/kfs:generate, .../agreement:generate, .../{docId}:sign | Disclosure and signing |
| POST /applications/{id}/payout:release | Start LoanPayout workflow |

Base path: `/api/customer-origination/v1/...`. The SRS lists **key** endpoints only; derive the rest from SPEC.md and publish the full OpenAPI 3.1 file at `services/customer-origination/contracts/openapi.yaml` before implementation.

## Events this package publishes

| Event | Consumers | Key payload |
|---|---|---|
| customer.MemberReady | collections, aml, audit, notifications *(+D-12)* | member, kyc ref |
| customer.ProductVersionApproved | loan-servicing, finance, collections | product version |
| origination.ApplicationRefused | notifications, compliance-reporting | reason code, notice due |
| origination.LoanApproved | payment-tracker, audit, notifications *(+D-01)* | terms |
| origination.PayoutConfirmed | loan-servicing, aml, notifications *(+D-02)* | ptx_id, value date, evidence; payload gains beneficiary name and MSISDN/account |

Publish one JSON Schema per event at `services/customer-origination/contracts/events/` using the §18.3 envelope.

## Events this package consumes

| Event | Producer | Key payload |
|---|---|---|
| loan.LoanClosed | loan-servicing | outcome; payload gains performance summary (max DPD, late-instalment count) |
| payments.AttemptStateChanged | payment-tracker | ptx, attempt, state |

## Synchronous dependencies (calls out)

- rule-engine `POST /evaluate`
- integration-hub ports IdentityVerification, CreditBureauEnquiry, AccountNameLookup
- aml (CDD screening + risk rating before a member becomes ready, FR-MEM-005 / FR-CMP-050)
- documents (KFS, agreement, guarantor disclosure, refusal letter rendering and signing)
- payment-tracker `POST /payments`, `GET /payments/{ptxId}` (inside the LoanPayout workflow)
- institution-iam (branch, centre, staff, lending-policy version, approval limits)
- smss-loan-math (quotes, KFS figures, EAR)

## Contract additions from DECISIONS.md (binding)

### APIs you now also provide

| Method and path | Purpose | Called by | Decision |
|---|---|---|---|
| POST /members/{id}:record-death | Record a death with certificate (maker-checker) | web-workspace | D-10 |
| POST /imports/{entity}?mode=dry-run|commit | Bulk import of members, groups, memberships, guarantors | migration-service | D-18 |

### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| customer.MemberRegistered | notifications, collections | member, language, branch, officer | D-01, D-12 |
| customer.MemberUpdated | collections | member, changed fields (non-sensitive), version | D-12 |
| customer.GroupChanged | collections, loan-servicing | group, centre, memberships, joint liability | D-12 |
| customer.MemberDeceased | loan-servicing, collections, notifications | member, date of death, certificate doc ref | D-10 |
| origination.ApplicationReceived | notifications | application, member, channel | D-01 |
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| collections.AttendanceSummarised | collections | member, month, meetings held, attended | D-21 |
| compliance.ComplaintOpened | compliance-reporting | complaint, member, loan, disputed amount | D-07, D-21 |
| compliance.ComplaintResolved | compliance-reporting | complaint, outcome | D-07, D-21 |
| payments.PaymentSettled | payment-tracker | ptx_id, purpose, amount, evidence source, value date | D-08 |
| institution.CentreChanged | institution-iam | centre, branch, officer, meeting schedule | D-12 |
| institution.PortfolioTransferred | institution-iam | transfer id, centres, from/to officer and branch, effective date | D-22 |
| institution.TaskDecided | institution-iam | task, business key, decision, approver, comment | D-24 |
| loan.LoanActivated | loan-servicing | existing payload | D-12 |
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Additional synchronous calls

- aml `POST /aml/screenings`, `GET /aml/members/{id}/eligibility-flag` (D-02, D-21)
- institution-iam `POST /tasks` (approvals, D-24) and `POST /portfolio-transfers/{id}:ack` (D-22)

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/customer-origination/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.
