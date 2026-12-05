# SMSS build decisions (binding)

These decisions were taken with the product owner on 4 Dec 2026 to close every gap found when splitting the SRS into work packages. Where a decision differs from the SRS text, **the decision wins**. Requirement IDs are unchanged; new events and APIs below are added to the contract set.

| ID | Topic | Raised as | Decision |
|---|---|---|---|
| D-01 | Notification triggers | Gap 1 | Add domain events for every FR-SHR-051 notice that had none: customer.MemberRegistered, origination.ApplicationReceived, loan.InstalmentDueSoon (T-1, from loan-servicing EOD), loan.StatementGenerated, loan.CollateralReleased, compliance.ComplaintAcknowledged / ComplaintDecided; and route origination.LoanApproved, collections.PaymentReceived and loan.InstalmentOverdue to notifications as well. |
| D-02 | AML screening contract | Gap 2 | aml provides POST /aml/screenings (synchronous, called by customer-origination per FR-MEM-005; returns clear / hit_held / review and a risk rating) and GET /aml/members/{id}/risk. aml also consumes origination.PayoutConfirmed (payload gains beneficiary name and MSISDN/account) and collections.PaymentReceived (payload gains payer identity) for FR-CMP-051 monitoring. |
| D-03 | Audit capture | Gap 3 | Audit outbox per service: the smss-chassis audit library writes an audit record (actor, action, entity, before/after, IP/device) to an `audit_outbox` table in the same transaction as the change; cdc-relay delivers it to audit `POST /audit-records`. Logins and failed logins come from a Keycloak event listener configured by institution-iam; sensitive-screen views and exports are written by web-workspace BFF and the exporting service through the same library. |
| D-04 | Raising exceptions | Gap 4 | One common event pair, `exception.Raised` and `exception.Resolved` (type, severity, source service and record, owner role, SLA), defined in smss-chassis and publishable by any service through its outbox. cdc-relay, which has no outbox, calls exceptions-recon `POST /exceptions` for dead-letters. exceptions-recon emits `exceptions.StatusChanged`, consumed by finance (period close), institution-iam (branch-day close) and the raising service. |
| D-05 | Inbound money and callbacks | Gap 5 | Flow is hub → payment-tracker → collections. integration-hub normalises every money callback and calls payment-tracker: `POST /payments/inbound` for C2B and bank credits, `POST /payments/{ptxId}/evidence` for payout callbacks and status-query results. payment-tracker records the facts and emits `payments.InboundPaymentRecorded`, which collections consumes to create the receipt. The collections `POST /webhooks/{provider}` endpoint in §18.2 is withdrawn; unknown-account callbacks (FR-COL-011) become a platform exception raised by the hub. |
| D-06 | Non-money inbound messages | Gap 6 | integration-hub publishes provider-neutral events through its own outbox: hub.CrbDisputeReceived, hub.ComplaintReferralReceived, hub.SubmissionAcknowledged, hub.SubmissionRejected (BoT, CRB file, FIU, insurer bordereau; carries the correlation ID returned when the submission was sent), hub.ClaimDecisionReceived, hub.ScreeningListPublished, hub.SmsDeliveryReport, hub.PaymentReversalReported (provider reversal or bounced bank deposit). |
| D-07 | Collections due-list data | Gap 7 | collections additionally consumes loan.RepaymentAllocated, loan.RepaymentReversed, loan.LoanClosed, loan.DeathRecorded, compliance.ComplaintOpened / ComplaintResolved. loan-servicing emits a daily `loan.DuePositionCalculated` batch after EOD (per branch: due today, arrears, payoff, last payment, next 7 days, flags), which collections stores in its own due-list tables. |
| D-08 | Missing finance postings | Gap 8 | New owner events, all consumed by finance: collections.ReceiptSuspended, SuspenseResolved, SuspenseRefunded, BankDepositRecorded; loan.LiabilityMovement (receive, refund, transfer, overpayment), loan.RecoveryReceived, loan.CollateralDisposalSettled, loan.FeeWaived; payments.PaymentSettled and payments.PaymentReversed (every purpose, including cash payout at branch and refunds). finance also consumes collections.PaymentReceived. |
| D-09 | Reporting store source | Gap 9 | A reporting projector (ordinary @Service/@Component classes) inside compliance-reporting reads row-level CDC from every service schema and builds MFI-partitioned facts (RLS on) in a separate reporting database. This is a declared, read-only exception to the §17 rule that no service reads another's tables. Each owning service publishes `contracts/<service>/reporting-view.yaml` (stable column list) and keeps it backward-compatible. sector-reports reads only from the reporting store. |
| D-10 | Recording a death | Gap 10 | customer-origination owns `POST /members/{id}:record-death` (certificate via documents, maker-checker) and emits customer.MemberDeceased. loan-servicing applies it to every open loan (flag, freeze penalties, open insurance claim) and emits loan.DeathRecorded, consumed by collections (contact frozen), notifications (suppress SMS to the deceased) and compliance-reporting. |
| D-11 | DFA device registry | Gap 11 | institution-iam owns device identity: `POST /devices/enrolment-codes`, `POST /devices:register` (DFA enrolment, public key), `POST /devices/{id}:block`, and Keycloak binding/revocation. It emits institution.DeviceEnrolled and institution.DeviceBlocked (also on staff deactivation, FR-SHR-023). collections keeps local device tables (public key for receipt signatures, sync cursors, receipt sequence, last sync) fed by those events, and quarantines pushes from blocked devices. |
| D-12 | DFA pull data sources | Gap 12 | dfa-sync (in collections) serves pull only from its own local tables, filled from events; pull never calls other services. It consumes customer.MemberRegistered / MemberUpdated / MemberReady / GroupChanged / ProductVersionApproved, loan events and loan.DuePositionCalculated, institution.CentreChanged / PortfolioTransferred, rule.RuleVersionApproved and documents.TemplatePublished. Its server sequence numbers are the pull cursors. |
| D-13 | Loan insurance contracts | Gap 13 | The optional insurance feature stays in loan-servicing (feature flag, ordinary layered classes) and emits loan.InsuranceEnrolled, InsurancePremiumCharged, InsurancePremiumRemitted, InsuranceClaimOpened, InsuranceClaimDecided, InsuranceProceedsApplied (surplus to estate as a liability refund). finance posts insurer payable, commission and proceeds; compliance-reporting and notifications consume claim events. Bordereau and claims go out through the hub Insurance port; decisions return as hub.ClaimDecisionReceived. |
| D-14 | Runtime: Docker Compose | Package 1 | The whole system runs from one Docker Compose project; Kubernetes, Helm, Argo CD and Istio are not used. Containers: PostgreSQL (single instance; tenancy level 2 = own schema, level 3 = own database in the same instance) plus a reporting PostgreSQL, Keycloak, Temporal (+ UI), APISIX (+ etcd), Vault, MinIO, ClamAV, a local Maven repository (Reposilite) for library artifacts, and the observability stack (OpenTelemetry collector, Prometheus, Grafana, Loki, Tempo). Services talk over an internal Compose network; every service-to-service call carries a Keycloak client-credentials JWT checked by Spring Security; TLS terminates at APISIX. INT-005 no-egress is enforced with `internal: true` Compose networks for all workloads. Each service has its own Dockerfile and Compose service, so it can be built, started and redeployed alone. Patroni HA, the DR data centre and internal mTLS (§22.2, NFR-SEC-002 internal part) are not built in this edition; they remain targets for a later production deployment. |
| D-15 | Build: Gradle Kotlin DSL | Package 1 | One Gradle (Kotlin DSL) multi-project repository; each package is its own module and each service is its own Spring Boot application. Convention plugins in `build-logic/` (Java 25, Spring Boot 4, Spring Data JPA, MapStruct, Flyway, Dockerfile build, OpenAPI lint, coverage gates; no Spring Modulith, no Lombok, no ArchUnit — D-27 to D-32) are owned by platform-compose. The DFA is a separate Android Gradle build in `apps/dfa-android`. |
| D-16 | Shared code: versioned chassis | Package 2 | No in-build shared module. `smss-chassis` is a set of libraries (tenant context + RLS, outbox/inbox, idempotency, problem+json, Money, clock, field encryption/masking, event envelope, audit outbox, exception events, service-to-service auth) published with semantic versions to the Maven repository. Every service declares it by coordinates and version in its own version catalog — never as `project(":libs:...")` — so each service is standalone, pins its own version and upgrades on its own schedule. |
| D-17 | smss-loan-math | Package 3 | Own package, published as a versioned library like the chassis and pinned per service. Golden test vectors are also published as JSON for the DFA's Kotlin port. |
| D-18 | Migration service | Package 4 | `migration-service` is a standalone Spring Boot app with its own staging schema (templates, validation, reports, book rebuilding, balance-confirmation SMS, cutover). Promotion goes only through bulk-import APIs provided by the owners: institution-iam (branches, centres, staff), customer-origination (members, groups, memberships, guarantors), loan-servicing (loans in history or balance mode, collateral, customer liabilities), finance (opening trial balance, bank accounts). Each import API supports dry-run and commit. |
| D-19 | qa-e2e | Package 5 | Own Gradle test module with no service code. It starts the full Docker Compose stack and drives the §24.2 suites with provider-sim triggers and simulated time; it can write scenarios early against the contracts. |
| D-20 | Branch-day close checks | Extra A | collections provides `GET /branch-days/{branchId}/{date}/close-readiness` (hand-overs, deposits, unapproved receipts, unsynced devices, custody differences, each classed financial or operational). institution-iam calls it on a close attempt and stores the result with the close record. |
| D-21 | Repeat-loan eligibility inputs | Extra B | loan.LoanClosed payload gains a performance summary (max DPD, late-instalment count). collections emits a monthly collections.AttendanceSummarised per member. customer-origination consumes compliance.ComplaintOpened / ComplaintResolved. aml provides `GET /aml/members/{id}/eligibility-flag`, returning only a neutral `refer_to_mlro` code, never case details (tipping-off control). |
| D-22 | Portfolio transfer | Extra C | institution-iam runs a PortfolioTransfer Temporal workflow: first it calls collections `GET /officers/{id}/pending-sync` and waits until the old device has pushed or has been blocked (device-loss route); then it emits institution.PortfolioTransferred. customer-origination, loan-servicing and collections each apply it with history and call `POST /portfolio-transfers/{id}:ack` on institution-iam; the workflow completes when all three have acknowledged. |
| D-23 | Usage metering | Extra D | Every service publishes a daily platform.UsageReported event (mfi_id, meter, quantity, date; provider calls carry the tariff profile). institution-iam aggregates them into the monthly usage statement; user counts come from Keycloak directly. |
| D-24 | Approval tasks | Extra E | institution-iam provides `POST /tasks` (type, business key, amount, required permission, maker, SLA, deep link), `GET /tasks/inbox` and `POST /tasks/{id}:decide`. Its MakerChecker workflow resolves eligible approvers from roles, limits and delegation and blocks the maker and any account linked to the same national ID (FR-SHR-001). It emits institution.TaskDecided; the requesting service consumes it and executes the command, re-checking its own guard. |
| D-26 | Device integrity check skipped | Extra F | FR-DFA-004 (root/emulator detection with Play Integrity) is out of scope for this edition: verifying it would need a call to Google, which INT-005 forbids. The requirement keeps its ID, marked deferred; no integrity port, simulator or app code is built for it. |
| D-27 | Code structure: traditional layered | Architecture | Every Spring Boot service uses a traditional layered structure, package by layer at the root: `com.smss.<service>.controller`, `.service`, `.repository`, `.entity`, `.dto`, `.mapper`, `.config`, `.event` (outbox publishing and `/events` consumers), `.client` (calls to other services), `.workflow` (Temporal), `.exception`, `.scheduler`. No DDD (no aggregates, value-object layers or domain/application/infrastructure split), no CQRS, no Spring Modulith, no hexagonal ports and adapters inside services. This supersedes the §21.2 'Spring Modulith' entry and the first two bullets of §21.4. |
| D-28 | Persistence: JPA + native SQL | Architecture | Spring Data JPA (Hibernate) entities and `JpaRepository` interfaces for normal work; `JdbcTemplate`/native SQL for heavy batch paths (end-of-day accrual/DPD/classification, provisioning, month-end close, CRB file, reports, bulk imports) to meet NFR-PERF-005 to 007. Every connection, JPA or JDBC, is tenant-scoped through smss-chassis (`SET app.mfi_id`, FR-PLT-010/011). Money fields are `BigDecimal` mapped to NUMERIC(18,2). This supersedes the §21.4 'jOOQ or Spring Data JDBC' rule. |
| D-29 | One schema per service | Architecture | Each service is one Spring Boot app with exactly one database schema named after it (e.g. `customer_origination`, `loan_servicing`, `collections`). In customer-origination the §17.2 `customer` and `origination` entities live in that one schema. Sub-areas (Member & Product vs Origination, collections' dfa-sync, loan-servicing's insurance feature, compliance-reporting's projector) are just classes in the normal layer packages, e.g. `MemberService`, `LoanApplicationService`, `DfaSyncController`, `InsuranceClaimService`, `ReportingProjectorService`. |
| D-30 | Events: outbox + Debezium CDC kept | Architecture | The transactional outbox with Debezium CDC (§21.3, cdc-relay) stays the only way services publish events. A `@Service` method annotated `@Transactional` saves the entity and the outbox row together; consumers expose `POST /events` in a controller that records the `event_id` in the inbox table before calling a service. The §18.3 envelope keeps its SRS field names (`aggregate_id`, `aggregate_seq`), used simply as 'id and sequence of the changed record'. |
| D-31 | Business logic and DTOs | Architecture | Controllers validate input (Bean Validation) and delegate; they hold no business logic. All business rules, §16 state transitions, rule-engine calls and transactions live in `@Service` classes. Entities are plain JPA classes without business methods, written by hand (no Lombok). Request/response DTOs and event payloads are Java records; MapStruct maps entity ↔ DTO. Entities never leave the service layer or appear in a controller signature. |
| D-32 | Architecture rules | Architecture | ArchUnit is not used (product owner, 4 Dec 2026). The rules below are followed by convention and checked in the mandatory code review of §21.4 (two approvals for code touching money, permissions or tenancy). (a) Calls go controller → service → repository only; controllers never use repositories or entities. (b) The §21.4 ban on double/float applies to the `entity`, `dto` and `service` packages (BigDecimal / chassis Money only); this replaces the §21.4 'static analysis forbids double and float' rule. (c) The §21.4 '90 % on domain modules' becomes ≥ 90 % line coverage on the `service` package; smss-loan-math keeps 100 % branch coverage with golden vectors. (d) Temporal workflows and activities live in `.workflow` and call `@Service` classes; the FR-SHR-030 workflow list is unchanged. |
| D-33 | Docs live in package directories | Team setup | Each package's AGENTS.md, SPEC.md and CONTRACTS.md live inside that package's own directory in the GitLab monorepo (e.g. `services/finance/`). Shared files sit at the repository root: SHARED-CORE.md, DECISIONS.md, README.md, contracts/CONTRACTS-INDEX.md. Spec and decision changes go through merge requests like code. |
| D-34 | Claude Code team workflow | Team setup | One GitLab repository with merge requests. Each developer owns several packages and runs one Claude Code session per package, each in its own git worktree and branch. A root CLAUDE.md holds the shared rules and every package directory has a CLAUDE.md that imports its AGENTS.md. The working practice is in CLAUDE-CODE-TEAM-GUIDE.md. |
| D-25 | Ownership confirmed | Ownership | §13.2 generic approvals → institution-iam; reporting store and §20.1–20.5 → compliance-reporting, FR-SHR-111 and §20.6 → sector-reports; §12.6 → aml service; loan insurance → loan-servicing module; INT-005 requirement → integration-hub, enforcement in Compose networks → platform-compose. |

## New events

| Event | Producer | Consumers | Key payload | Decision |
|---|---|---|---|---|
| customer.MemberRegistered | customer-origination | notifications, collections | member, language, branch, officer | D-01, D-12 |
| customer.MemberUpdated | customer-origination | collections | member, changed fields (non-sensitive), version | D-12 |
| customer.GroupChanged | customer-origination | collections, loan-servicing | group, centre, memberships, joint liability | D-12 |
| customer.MemberDeceased | customer-origination | loan-servicing, collections, notifications | member, date of death, certificate doc ref | D-10 |
| origination.ApplicationReceived | customer-origination | notifications | application, member, channel | D-01 |
| loan.InstalmentDueSoon | loan-servicing | notifications | loan, due date, amount due | D-01 |
| loan.StatementGenerated | loan-servicing | notifications | loan, month, document ref, balance | D-01 |
| loan.CollateralReleased | loan-servicing | notifications, compliance-reporting | collateral, loan, released on | D-01 |
| loan.DuePositionCalculated | loan-servicing | collections | branch, business date, per-loan due today / arrears / payoff / last payment / next 7 days / flags | D-07, D-12 |
| loan.DeathRecorded | loan-servicing | collections, notifications, compliance-reporting | loan, member, date, insured | D-10 |
| loan.LiabilityMovement | loan-servicing | finance, compliance-reporting | liability type, movement (receive, refund, transfer, overpayment), amount, member, loan | D-08 |
| loan.RecoveryReceived | loan-servicing | finance, compliance-reporting | loan, amount, value date | D-08 |
| loan.CollateralDisposalSettled | loan-servicing | finance, compliance-reporting | collateral, proceeds, costs, applied to loan, refund to borrower | D-08 |
| loan.FeeWaived | loan-servicing | finance, compliance-reporting | loan, fee type, amount, approver | D-08 |
| loan.InsuranceEnrolled | loan-servicing | finance, compliance-reporting | loan, policy, cover, premium basis | D-13 |
| loan.InsurancePremiumCharged | loan-servicing | finance | loan, premium amount, insurer | D-13 |
| loan.InsurancePremiumRemitted | loan-servicing | finance | insurer, period, amount, bordereau ref | D-13 |
| loan.InsuranceClaimOpened | loan-servicing | compliance-reporting, notifications | claim, loan, cause | D-13 |
| loan.InsuranceClaimDecided | loan-servicing | compliance-reporting, notifications, finance | claim, decision, amount | D-13 |
| loan.InsuranceProceedsApplied | loan-servicing | finance, compliance-reporting | claim, amount applied, surplus to estate | D-13 |
| collections.ReceiptSuspended | collections | finance | receipt, amount, channel, value date | D-08 |
| collections.SuspenseResolved | collections | finance | receipt, linked loan, approver | D-08 |
| collections.SuspenseRefunded | collections | finance | receipt, refund ptx_id | D-08 |
| collections.BankDepositRecorded | collections | finance | branch, officer, amount, deposit slip ref | D-08 |
| collections.AttendanceSummarised | collections | customer-origination | member, month, meetings held, attended | D-21 |
| compliance.ComplaintOpened | compliance-reporting | collections, customer-origination, loan-servicing | complaint, member, loan, disputed amount | D-07, D-21 |
| compliance.ComplaintResolved | compliance-reporting | collections, customer-origination, loan-servicing | complaint, outcome | D-07, D-21 |
| compliance.ComplaintAcknowledged | compliance-reporting | notifications | complaint, acknowledgement number, SLA due | D-01 |
| compliance.ComplaintDecided | compliance-reporting | notifications | complaint, decision letter ref, BoT referral right | D-01 |
| payments.InboundPaymentRecorded | payment-tracker | collections | ptx_id, provider txn id, receiving account, payer, amount, value date | D-05 |
| payments.PaymentSettled | payment-tracker | finance, customer-origination, loan-servicing, collections | ptx_id, purpose, amount, evidence source, value date | D-08 |
| payments.PaymentReversed | payment-tracker | finance, loan-servicing, collections | ptx_id, purpose, reversal evidence | D-08 |
| hub.CrbDisputeReceived | integration-hub | compliance-reporting | bureau, dispute ref, subject | D-06 |
| hub.ComplaintReferralReceived | integration-hub | compliance-reporting | BoT ref, complainant, details | D-06 |
| hub.SubmissionAcknowledged | integration-hub | compliance-reporting, aml, loan-servicing | port, correlation id, ack ref | D-06 |
| hub.SubmissionRejected | integration-hub | compliance-reporting, aml, loan-servicing | port, correlation id, reason, rejection file ref | D-06 |
| hub.ClaimDecisionReceived | integration-hub | loan-servicing | insurer, claim ref, decision, amount | D-06, D-13 |
| hub.ScreeningListPublished | integration-hub | aml | list, version, entries ref | D-06 |
| hub.SmsDeliveryReport | integration-hub | notifications | message id, final status, delivered at | D-06 |
| hub.PaymentReversalReported | integration-hub | payment-tracker | provider, provider txn id, reason (reversal, bounced deposit) | D-06 |
| institution.DeviceEnrolled | institution-iam | collections | device, user, public key, app version | D-11 |
| institution.DeviceBlocked | institution-iam | collections | device, reason, blocked at | D-11 |
| institution.CentreChanged | institution-iam | collections, customer-origination | centre, branch, officer, meeting schedule | D-12 |
| institution.PortfolioTransferred | institution-iam | customer-origination, loan-servicing, collections | transfer id, centres, from/to officer and branch, effective date | D-22 |
| institution.TaskDecided | institution-iam | customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, rule-engine | task, business key, decision, approver, comment | D-24 |
| rule.RuleVersionApproved | rule-engine | collections | rule key, version, effective from | D-12 |
| documents.TemplatePublished | documents | collections | template, language, version | D-12 |
| exception.Raised / exception.Resolved | any service (via smss-chassis) | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| exceptions.StatusChanged | exceptions-recon | finance, institution-iam, raising service | exception, status, severity, blocks close | D-04 |
| platform.UsageReported | every service | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | every service (via smss-chassis) | audit | actor, action, entity, before/after, IP/device | D-03 |

## Consumers added to existing §18.4 events

| Event | Added consumers | Payload change | Decision |
|---|---|---|---|
| origination.LoanApproved | notifications | — | D-01 |
| origination.PayoutConfirmed | aml, notifications | payload gains beneficiary name and MSISDN/account | D-02 |
| collections.PaymentReceived | notifications, finance | payload gains payer identity | D-01, D-02, D-08 |
| loan.InstalmentOverdue | notifications | — | D-01 |
| loan.RepaymentAllocated | collections | — | D-07 |
| loan.RepaymentReversed | collections | — | D-07 |
| loan.LoanClosed | collections | payload gains performance summary (max DPD, late-instalment count) | D-07, D-21 |
| customer.MemberReady | notifications | — | D-12 |
| loan.LoanActivated | customer-origination | — | D-12 |

## New APIs

| Service | Method and path | Purpose | Called by | Decision |
|---|---|---|---|---|
| aml | POST /aml/screenings; GET /aml/members/{id}/risk | Synchronous CDD screening and risk rating (FR-MEM-005) | customer-origination | D-02 |
| aml | GET /aml/members/{id}/eligibility-flag | Neutral refer_to_mlro flag for repeat-loan eligibility | customer-origination | D-21 |
| audit | POST /audit-records | Delivery endpoint for audit_outbox records | cdc-relay | D-03 |
| exceptions-recon | POST /exceptions; GET /exceptions?...; POST /exceptions/{id}:assign, :resolve | Raise (relay dead-letters, sync callers), list and work exceptions | cdc-relay, web-workspace | D-04 |
| payment-tracker | POST /payments/inbound | Inbound C2B and bank credits from the hub | integration-hub | D-05 |
| payment-tracker | POST /payments/{ptxId}/evidence | Payout callbacks and status-query results from the hub | integration-hub | D-05 |
| customer-origination | POST /members/{id}:record-death | Record a death with certificate (maker-checker) | web-workspace | D-10 |
| customer-origination | POST /imports/{entity}?mode=dry-run|commit | Bulk import of members, groups, memberships, guarantors | migration-service | D-18 |
| loan-servicing | POST /imports/{entity}?mode=dry-run|commit | Bulk import of loans (history or balance mode), collateral, liabilities | migration-service | D-18 |
| finance | POST /imports/{entity}?mode=dry-run|commit | Opening trial balance, bank accounts | migration-service | D-18 |
| institution-iam | POST /imports/{entity}?mode=dry-run|commit | Branches, centres, staff | migration-service | D-18 |
| institution-iam | POST /devices/enrolment-codes; POST /devices:register; POST /devices/{id}:block | DFA device identity, binding, revocation | web-workspace, dfa-mobile | D-11 |
| institution-iam | POST /tasks; GET /tasks/inbox; POST /tasks/{id}:decide | Generic maker-checker tasks and the single inbox | all business services, web-workspace | D-24 |
| institution-iam | POST /portfolio-transfers; POST /portfolio-transfers/{id}:ack | Start a transfer; owners acknowledge it was applied | web-workspace; customer-origination, loan-servicing, collections | D-22 |
| collections | GET /branch-days/{branchId}/{date}/close-readiness | Close-check data for branch-day close | institution-iam | D-20 |
| collections | GET /officers/{id}/pending-sync | Whether an officer's device has unsynced items | institution-iam | D-22 |

## Withdrawn APIs

| Service | Method and path | Decision |
|---|---|---|
| collections | POST /webhooks/{provider} (hub only) | D-05 |

## Requirements deferred

- **FR-DFA-004** root/emulator detection (D-26).

## SRS text superseded by the runtime decisions (D-14 to D-16)

- §21.2 rows *Container platform* (Kubernetes, Helm, Argo CD) and *Service mesh* (Istio): replaced by Docker Compose and Keycloak client-credentials JWT between services.
- §22.2 HA/DR (Patroni, streaming replication to DR, failover drills) and NFR-SEC-002 internal mTLS: production targets, not built in this edition. TLS at APISIX still applies.
- §22.1 performance targets still apply, measured on the Compose stack in pre-production sizing.
- §5.2 tenancy levels still apply on one PostgreSQL instance: level 1 shared schema, level 2 own schema, level 3 own database; NFR-ARC-003 one replication slot per database still applies.
- §21.2 'Spring Modulith inside each service' and §21.4 bullets 1–2 (modular monolith, hexagonal structure) and 4 (jOOQ / Spring Data JDBC): replaced by the layered structure, Spring Data JPA + native SQL for batches, records + MapStruct (D-27 to D-31).
- §17.2 `customer` and `origination` schemas: merged into the single `customer_origination` schema (D-29).
- §21.4 'static analysis forbids double and float in domain packages': replaced by a code-review check on entity, dto and service code; ArchUnit is not used (D-32).
- Shared code reaches services only as versioned artifacts (D-16, D-17).
