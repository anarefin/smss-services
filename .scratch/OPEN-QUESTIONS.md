# Open questions still inside tickets

93 questions. Tickets are marked ready-for-agent; an implementing agent stops at the open-question criterion and asks (root CLAUDE.md).

## aml (4)

- [03: CDD screening against simulated sanctions and PEP lists with risk rating](../services/aml/issues/03-cdd-screening-and-risk-rating.md): which lists the FIU designates beyond the UN list (OI-14).
- [04: MLRO cases from alerts and screening reviews with tipping-off controls](../services/aml/issues/04-mlro-case-management-tipping-off.md): whether internal auditors and BoT examiners may see AML audit entries, given the tipping-off rule.
- [06: STR filing to the FIU through the hub with submission evidence](../services/aml/issues/06-str-filing-to-fiu.md): final FIU format and channel (OI-14).
- [07: AML obligation scope switched on per MFI category profile](../services/aml/issues/07-aml-scope-profile-per-mfi-category.md): the mapping from MFI category to AML obligations (WP2 §10, OI-14) is not given; confirm the source and whether it lives in the rule engine.

## audit (2)

- [03: Append-only ingestion of audit records from every service](../services/audit/issues/03-audit-record-ingestion.md): the relay call carries a service token, not the tenant's; confirm that taking mfi_id from the audit record (validated against the envelope) is acceptable under "tenant from the token only".
- [05: Audit search and export for internal auditors and BoT examiners](../services/audit/issues/05-audit-search-and-export.md): export file format and whether AML case activity is excluded from examiner exports (tipping-off).

## cdc-relay (1)

- [08: Relay usage metering and handling exceptions.StatusChanged for its dead-letters](../services/cdc-relay/issues/08-relay-usage-and-exception-status.md): D-04 says the relay has no outbox, yet its contract lists platform.UsageReported and audit records as published events; confirm whether the relay gets its own outbox table or reports usage another way.

## collections (2)

- [17: Collection conduct controls](../services/collections/issues/17-collection-conduct-controls.md): which calendar defines "working days" (MFI branch calendar from institution-iam, national public holidays, or a rule-engine list)? Not specified in SPEC/DECISIONS.
- [19: Formal recovery actions, external collectors and recovery charges](../services/collections/issues/19-formal-recovery-and-collectors.md): where does collections read the agreement's charge clauses (loan view from loan-servicing or product version from customer-origination)? Not specified in the contracts.

## compliance-reporting (3)

- [09: Regulatory profile and reporting calendar](../services/compliance-reporting/issues/09-regulatory-profile-and-calendar.md): how reminders reach the preparer/approver – no reminder event to notifications is in the contracts (compliance.ReturnReady is the nearest); confirm channel or raise a change request
- [19: CRB disputes with a 15-working-day clock](../services/compliance-reporting/issues/19-crb-disputes.md): which integration-hub port/operation carries the dispute response back to the bureau (CreditBureauFile has no dispute response listed)
- [22: BoT-referred complaints and escalation to BoT](../services/compliance-reporting/issues/22-bot-referred-complaints.md): how the 10-day BoT clock counts (calendar vs working days) and how the "extension up to half" is granted – BR-CMP-006 does not say

## customer-origination (2)

- [06: Maker-checker member data changes and death recording](../services/customer-origination/issues/06-member-changes-and-death.md): no contract exists for sending an OTP SMS for phone verification (FR-MEM-001/007); raise a change request to notifications/integration-hub or confirm name lookup is the only verification path
- [20: Versioned disclosure templates tied to lending policy](../services/customer-origination/issues/20-disclosure-templates.md): whether template storage and approval live in documents (documents.TemplatePublished) or here; confirm ownership before implementing the approval step

## dfa-mobile (9)

- [01: Publish the DFA consumer contracts (sync, device enrolment, receipt signing payload)](../apps/dfa-android/issues/01-publish-dfa-consumer-contracts.md): the §14.3 online-only functions (NIDA verify, CRB enquiry, branch-manager approval, mobile money push request) have no call path in this package's CONTRACTS.md, which lists only collections sync and Keycloak. Raise a change request asking whether they go through sync or direct domain APIs through APISIX.
- [04: Daily offline sign-in with PIN or biometric](../apps/dfa-android/issues/04-offline-sign-in-pin-biometric.md): FR-DFA-002 does not define how a supervisor authorises the session that syncs kept receipts (supervisor online sign-in on the officer's device, or approval from web). Confirm before building that step.
- [09: Loan view with schedule, arrears and dated payoff quote](../apps/dfa-android/issues/09-loan-view-with-dated-payoff.md): who owns the Kotlin port (AGENTS.md implies dfa-mobile; smss-loan-math publishes only the vectors)? Confirm before starting.
- [11: Receipt cancellation, held receipts and conflict visibility](../apps/dfa-android/issues/11-receipt-cancel-held-and-conflicts.md): how is the supervisor PIN checked offline (a supervisor credential sealed on the officer's device, or online only)? The SPEC does not say.
- [11: Receipt cancellation, held receipts and conflict visibility](../apps/dfa-android/issues/11-receipt-cancel-held-and-conflicts.md): the API path for the mobile-money push request from the device is not in this package's contracts (see #01).
- [15: Member registration and group/centre work in the field](../apps/dfa-android/issues/15-member-and-group-capture.md): the NIDA verify call path and the group and consent commands are not in this package's contracts (see #01).
- [17: KFS and agreement signing, guarantor disclosure and branch-manager approval](../apps/dfa-android/issues/17-signing-and-branch-manager-approval.md): how the approved KFS and agreement reach the device for offline signing (pulled as documents, or rendered on the device from templates) is not defined.
- [17: KFS and agreement signing, guarantor disclosure and branch-manager approval](../apps/dfa-android/issues/17-signing-and-branch-manager-approval.md): the call path for DFA branch-manager approval (institution-iam task decide or customer-origination approve) is not in this package's contracts (see #01).
- [18: Complaint capture with acknowledgement number](../apps/dfa-android/issues/18-complaint-capture.md): the SPEC says the DFA "issues" the acknowledgement number, but compliance-reporting owns complaints. Is it a device-issued provisional number mapped on sync, or only available online?

## documents (5)

- [03: Encrypted document store with metadata and versions](../services/documents/issues/03-encrypted-document-store.md): retention class vocabulary and which document types map to which class (NFR-RET-001 values pending counsel, OI-06)
- [04: Virus scan, image compression and size limits on upload](../services/documents/issues/04-virus-scan-and-size-limits.md): what happens when an image cannot be compressed under 1 MB at acceptable legibility (refuse or store at best effort)
- [04: Virus scan, image compression and size limits on upload](../services/documents/issues/04-virus-scan-and-size-limits.md): allowed file types and size limits for files that are neither images nor PDFs (e.g. MT940/CSV/XLSX statements, return files)
- [05: Versioned bilingual templates rendered to PDF/A](../services/documents/issues/05-versioned-bilingual-template-rendering.md): whether template publishing needs maker-checker and who may publish (SSE vs MFI); SPEC does not say
- [06: Daily usage metering](../services/documents/issues/06-usage-metering.md): the exact meter list for documents is not defined in D-23

## exceptions-recon (5)

- [03: Exception register: raise, list, assign, resolve](../services/exceptions-recon/issues/03-exception-register-and-lifecycle.md): collections may also raise `exception.Raised` for the same custody difference; confirm whether exceptions-recon should create one from `collections.CustodyDifference` or rely on collections raising it (risk of duplicates)
- [03: Exception register: raise, list, assign, resolve](../services/exceptions-recon/issues/03-exception-register-and-lifecycle.md): which exception types require an approver on resolution (SPEC lists "approver" but not when it is mandatory)
- [04: Critical paging and close blockers](../services/exceptions-recon/issues/04-critical-paging-and-close-blockers.md): notifications' published contract has no paging endpoint yet; a change request to notifications may be needed
- [04: Critical paging and close blockers](../services/exceptions-recon/issues/04-critical-paging-and-close-blockers.md): which severities/types block a branch-day close versus a period close (FR-FIN-023 and FR-FIN-050 name critical exceptions; financial exceptions are not specified)
- [05: Daily usage metering](../services/exceptions-recon/issues/05-usage-metering.md): which meter(s) exceptions-recon owns (e.g. exceptions raised) is not defined in D-23

## finance (11)

- [03: Chart of accounts template and control accounts](../services/finance/issues/03-chart-of-accounts.md): BoT regulatory mapping codes are pending OI-04; mapping code is nullable/pending until templates arrive
- [07: Posting rules for loan-servicing events](../services/finance/issues/07-loan-servicing-posting-rules.md): account mapping for insurer payable/commission and collateral-disposal costs is not given in §11.3 (D-13, D-08 name the events only)
- [08: Posting rules for collections and payment events](../services/finance/issues/08-collections-and-payment-posting-rules.md): which policy key decides custody shortage receivable vs expense (SPEC says "per policy")
- [10: Statement import and auto-matching](../services/finance/issues/10-statement-import-and-auto-matching.md): fuzzy reference match threshold is not specified; make it a rule-engine parameter
- [11: Daily reconciliation controls and critical breaks](../services/finance/issues/11-daily-controls-and-critical-breaks.md): where the loan and customer-liability subledger totals come from (event-built local totals vs a loan-servicing API); confirm with loan-servicing contract
- [13: Daily capital monitoring and capital restoration case](../services/finance/issues/13-capital-monitoring-and-restoration.md): SPEC has no dividend declaration function in finance; confirm where dividends are declared and how the block is enforced there
- [13: Daily capital monitoring and capital restoration case](../services/finance/issues/13-capital-monitoring-and-restoration.md): which GL accounts make up each reg. 3 component (account tagging), and whether any deductions apply
- [14: Daily liquid assets ratio monitoring](../services/finance/issues/14-liquidity-monitoring.md): which accounts count as eligible treasury bills and bonds per reg. 47(2) (account flag needed in the chart)
- [18: Expense and other-income vouchers](../services/finance/issues/18-expense-and-income-vouchers.md): tax types and rates for voucher tax lines (VAT, withholding) are not specified; take them from the rule engine once defined
- [19: Borrowings and funding facilities](../services/finance/issues/19-borrowings-and-funding.md): interest accrual convention for borrowings (day count, method) is not specified
- [21: Daily usage metering](../services/finance/issues/21-usage-metering.md): finance's meter list is not defined in D-23

## institution-iam (7)

- [06: MFI profile and organisation tree (regions, branches, centres)](../services/institution-iam/issues/06-mfi-profile-and-organisation-tree.md): institution-iam owns no loan data. Which contract tells it a branch still has active loans (loan-servicing API, or completion of a portfolio transfer covering every centre of the branch)?
- [11: BoT regulatory change submissions workflow](../services/institution-iam/issues/11-bot-regulatory-change-submissions.md): exact form layouts follow BoT templates not yet received (OI-04); templates are loaded as data when received, and no layout is invented
- [15: Branch-day exception classification, provisional close and reopen](../services/institution-iam/issues/15-branch-day-exceptions-provisional-close-reopen.md): postings happen in finance, collections and loan-servicing, and the catalogue has no BranchDayReopened event. How do they learn a day is reopened so they can flag their postings (new event via change request, or BranchDayOpened with a reopened flag)?
- [18: Opening-balance certification, segregated-liability shortfall block and posting gate](../services/institution-iam/issues/18-opening-balance-certification.md): which contracts supply reconciliation totals (customer count, loan balances, GL, segregated liability balance) to institution-iam — migration-service, finance, loan-servicing APIs are not listed in CONTRACTS.md
- [20: MFI exit export, read-only retention and destruction certificate](../services/institution-iam/issues/20-mfi-exit-export-and-retention.md): retention period by record class is not decided (OI-06, default 10 years); build it as a configurable parameter only
- [20: MFI exit export, read-only retention and destruction certificate](../services/institution-iam/issues/20-mfi-exit-export-and-retention.md): institution-iam cannot read other services' schemas. Which contract produces each service's export (per-service export API, reporting store, or platform-compose job)?
- [21: TenancyMove workflow between tenancy levels](../services/institution-iam/issues/21-tenancy-move-workflow.md): copying other services' schemas crosses the one-owner rule. Who performs the copy (platform-compose tooling, or per-service move endpoints)?

## integration-hub (2)

- [03: Per-MFI adapter binding with credentials in Vault](../services/integration-hub/issues/03-per-mfi-adapter-binding-with-vault-credentials.md): which component triggers simulator credential generation at onboarding stage 2 (institution-iam onboarding workflow calling the hub, or a hub-owned step) and how provider-sim learns the same credentials
- [08: Per-MFI metering with tariff table and SIMULATED marking](../services/integration-hub/issues/08-metering-tariffs-and-simulated-marking.md): where the INT-007 rule "SIMULATED records can never be migrated into an environment bound to live providers" is enforced (migration-service import guard, hub binding switch, or both)

## loan-servicing (7)

- [03: Loan activation from payout, first schedule and loan view](../services/loan-servicing/issues/03-loan-activation-and-schedule.md): which event/channel delivers the revised schedule by SMS and print at next visit (no dedicated event in the contract; LoanActivated payload or a new event?).
- [08: Daily classification, month-end freeze and group default](../services/loan-servicing/issues/08-classification-and-group-default.md): source of the meeting day for the grace window (institution.CentreChanged is not consumed by loan-servicing).
- [16: Write-off under maker-checker and post-write-off recovery](../services/loan-servicing/issues/16-write-off-and-recovery.md): how loan-servicing verifies the full provision exists / waits for finance top-up (no finance API or event for provision status is in the contracts).
- [16: Write-off under maker-checker and post-write-off recovery](../services/loan-servicing/issues/16-write-off-and-recovery.md): trigger for active/in_arrears → in_recovery (§16.2 "recovery notice expired + recovery action"): collections.RecoveryNoticeIssued is not consumed by loan-servicing and no command is defined.
- [19: Refinance and cancellation closures](../services/loan-servicing/issues/19-refinance-and-payout-reversal-closures.md): which PayoutConfirmed field identifies the loan being refinanced (not listed in the contract key payload).
- [21: Loan insurance setup, enrolment at payout, premiums and bordereau (feature flag)](../services/loan-servicing/issues/21-loan-insurance-setup-and-enrolment.md): how customer-origination obtains premium/cover for KFS and EAR (no loan-servicing API or event for it in the contract; OI-15 scope pending).
- [24: Portfolio transfer application and complaint flags](../services/loan-servicing/issues/24-portfolio-transfer-and-complaint-flags.md): whether a complaint's disputed amount should suspend penalties or collection on the loan (no behaviour specified).

## migration-service (4)

- [01: Publish the migration-service contract (OpenAPI, events, reporting view)](../services/migration-service/issues/01-publish-migration-service-contract.md): / change request: no contract exists for (a) how migration-service tells institution-iam that onboarding stage 3–4 gates are met (validation clean, liabilities tie-out, reconciliation results for the FR-PLT-021 certificate), (b) sending a balance-confirmation SMS (notifications publishes no API), or (c) receiving the borrower's SMS reply keyword. Raise change requests in CHANGE-REQUESTS.md naming institution-iam, notifications and integration-hub rather than inventing endpoints.
- [09: Borrower balance-confirmation SMS with dispute keyword to complaint](../services/migration-service/issues/09-borrower-balance-confirmation-sms.md): no contract carries an outbound SMS request from migration-service or an inbound SMS reply to it; blocked on the change requests raised in #01 (notifications / integration-hub).
- [09: Borrower balance-confirmation SMS with dispute keyword to complaint](../services/migration-service/issues/09-borrower-balance-confirmation-sms.md): should the campaign run against staging (before promotion) or the promoted position; the SPEC does not say. Ordered after promotion here pending answer.
- [10: Cutover runbook, dress rehearsal and hypercare](../services/migration-service/issues/10-cutover-runbook-and-dress-rehearsal.md): the interface for the certificate hand-off and stage 3–5 gates with institution-iam is not in any contract (change request raised in #01).

## notifications (3)

- [05: Borrower notice catalogue for the standard notification events](../services/notifications/issues/05-borrower-notice-catalogue.md): which service produces the paper letter for the reg. 56 notice (notifications has no Letter port; documents or collections may own it).
- [06: Staff alerts, insurance claim notices and suppression for deceased members](../services/notifications/issues/06-staff-alerts-insurance-deceased-suppression.md): who receives insurance claim notices for a deceased borrower (estate contact is not in any payload).
- [07: Marketing messages only to members with marketing consent](../services/notifications/issues/07-marketing-consent-filter.md): no event or API in the contracts triggers marketing messages; confirm the source (for example an MFI campaign API) before building beyond the filter.

## payment-tracker (4)

- [01: Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)](../services/payment-tracker/issues/01-publish-payment-tracker-contract.md): no contract tells payment-tracker that Finance has reconciled a payment (FR-SHR-041 "reconciled"); raise a change request in CHANGE-REQUESTS.md naming finance (event or API) rather than inventing one.
- [03: Payout payment record and first attempt (created → sent → accepted)](../services/payment-tracker/issues/03-payout-payment-record-and-first-attempt.md): CONTRACTS.md says payment-tracker consumes origination.LoanApproved (terms), but FR-ORG-050 has origination create the payout itself; confirm what payment-tracker must do on LoanApproved (pre-register an expected payout, or nothing) before implementing that consumer.
- [04: Per-provider settlement and finality rules](../services/payment-tracker/issues/04-per-provider-finality-rules.md): confirm whether finality rules are owned and served by integration-hub's provider profile (and fetched) or configured in payment-tracker; the SPEC says "configuration per provider" without naming the owner.
- [05: Settlement evidence and the three independent facts (accepted, settled, reconciled)](../services/payment-tracker/issues/05-settlement-evidence-and-the-three-facts.md): the mechanism by which Finance reports a reconciliation match (FR-SHR-041 "reconciled") is not in any contract; implement the reconciled fact only once the change request raised in #01 is resolved.

## platform-compose (3)

- [06: Backups with point-in-time recovery, restore test and recovery evidence](../deploy/issues/06-backups-pitr-recovery-evidence.md): NFR-AVL-007 requires synchronous commit to a standby, which D-14 excludes from this edition; confirm that documenting it as a production target is acceptable for go-live evidence.
- [07: Per-MFI status page, incident notices and planned-maintenance announcements](../deploy/issues/07-status-page-maintenance-notices.md): NFR-AVL-002 says maintenance is "outside 22:00–05:00 EAT"; confirm whether maintenance is allowed only inside 22:00–05:00 (night window) or only outside it.
- [10: `minimal` and `core` Compose profiles with optional dependencies](../deploy/issues/10-minimal-compose-profile.md): which services make up `minimal` (proposed: institution-iam, rule-engine, customer-origination, loan-servicing, collections, payment-tracker, finance, integration-hub, provider-sim, cdc-relay, audit) and the memory target (proposed ≤ 6 GB [Default]).

## provider-sim (3)

- [02: provider-sim service skeleton on smss-chassis, isolated to the hub](../services/provider-sim/issues/02-service-skeleton-on-chassis.md): how per-MFI simulator credentials generated at onboarding (FR-PLT-040, onboarding stage 2) are made known to provider-sim (shared Vault path, onboarding call, or hub-side registration) — SIM-001 forbids provider-sim calling anything but the hub
- [06: Outcome palette, signed callback delivery to the hub and outage windows](../services/provider-sim/issues/06-outcome-palette-callbacks-and-outages.md): how the per-profile HMAC signing secret is shared between provider-sim and integration-hub (Vault path, onboarding)
- [07: Simulated clock advance per environment](../services/provider-sim/issues/07-simulated-clock.md): the mechanism by which the chassis clock in other services obtains the simulated time (pull from provider-sim, pushed offset, or shared infrastructure store) — must be agreed with smss-chassis; SIM-001 allows provider-sim to call only the hub

## qa-e2e (3)

- [12: Go-live automated proof: pilot end-to-end run, port contract suites and no-egress in every environment](../tests/e2e/issues/12-go-live-automated-proof.md): whether this proof is executed and owned in the qa-e2e suite (D-19) with integration-hub as requirement owner, since it needs every business service's features, not only their contracts
- [13: Performance and recovery evidence on the pre-production-sized stack](../tests/e2e/issues/13-performance-and-dr-evidence.md): a DR-site failover drill is out of this edition (D-14); confirm a full restore drill is accepted as DR evidence for go-live.
- [14: Go-live sign-off evidence pack: penetration test, counsel and BoT approvals, live-provider steps, runbooks](../tests/e2e/issues/14-go-live-signoff-evidence-pack.md): OI-01 and OI-24 depend on external parties; confirm whether go-live for this simulated edition requires them or only records them as pending.

## sector-reports (4)

- [04: MFI opt-in per indicator set and minimum-group rule](../services/sector-reports/issues/04-opt-in-and-group-threshold.md): does a non-opted-in MFI still contribute to sector-wide aggregate totals, or is it excluded entirely?
- [04: MFI opt-in per indicator set and minimum-group rule](../services/sector-reports/issues/04-opt-in-and-group-threshold.md): who the SSE/TAMFI/TAMIU/FSDT users are and how they access outputs (role in the web workspace, export) given no egress outside Compose
- [06: Rural/urban, MSME and employment outreach indicators](../services/sector-reports/issues/06-geographic-msme-and-employment-indicators.md): which package owns and publishes the ward classification reference (OI-19) into the reporting store
- [07: Digitisation, platform adoption and complaints rate indicators](../services/sector-reports/issues/07-digitisation-adoption-and-complaints-indicators.md): RPT-S07 "processing time" – which processing (application to disbursement?) is meant

## smss-chassis (2)

- [15: Data subject request log, retention schedules and breach register support](../libs/smss-chassis/issues/15-data-subject-requests-retention-breach.md): which service hosts the breach register and runs the PDPC notification workflow (a library cannot own a workflow or screens); confirm owner before building beyond the shared recording API.
- [15: Data subject request log, retention schedules and breach register support](../libs/smss-chassis/issues/15-data-subject-requests-retention-breach.md): final retention periods per record class (OI-06).

## smss-loan-math (2)

- [05: Classification, provisioning and portfolio ratios (PAR)](../libs/smss-loan-math/issues/05-classification-provisioning-and-par.md): BR-LSV-008 leaves housing DPD 0–90 "per OI-03"; the library must not assume a class for that range until OI-03 is decided (accept it as a parameter and fail clearly if absent).
- [05: Classification, provisioning and portfolio ratios (PAR)](../libs/smss-loan-math/issues/05-classification-provisioning-and-par.md): write-off ratio, portfolio yield, operating expense ratio and repayment rate are "defined in the report catalogue (section 20)" but no formula is given in the SPEC; do not implement them until the definitions are supplied.

## web-workspace (5)

- [03: Audit of sensitive-screen views and exports](../apps/web-workspace/issues/03-sensitive-view-and-export-audit.md): AGENTS.md says the BFF holds no business data, while D-03 needs a BFF-owned audit outbox schema. Confirm with platform-compose that a `web_workspace` schema is provisioned.
- [13: DFA device administration, sync status and receipt rebuild](../apps/web-workspace/issues/13-dfa-device-administration.md): no collections endpoint for receipt rebuild or device gap data is in CONTRACTS-INDEX; a change request is needed (raised in #01).
- [18: AML alerts, cases and STR filing (MLRO)](../apps/web-workspace/issues/18-aml-case-workspace.md): the SPA must never show that a member is under AML review to non-AML roles (tipping-off). Confirm which flags other screens may show (for example the neutral refer_to_mlro flag, D-21).
- [22: SSE admin console: MFI register, onboarding, tenancy and support access](../apps/web-workspace/issues/22-sse-admin-console.md): no support-access request or approval endpoint is in CONTRACTS-INDEX; a change request to institution-iam is needed (raised in #01).
- [24: Sector portal for SSE, TAMFI, TAMIU and FSDT analysts](../apps/web-workspace/issues/24-sector-portal.md): no sector-reports query endpoint is in CONTRACTS-INDEX; it depends on sector-reports#01 publishing one (raised in #01).
