# finance – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| GET /gl/trial-balance?period=, POST /journals (manual), POST /statements:import | Ledger |
| POST /periods/{id}:close | Start PeriodClose |

Base path: `/api/finance/v1/...`. The SRS lists **key** endpoints only; the full published contract is below (CC-010).

## Published contract files (CC-010)

| File | What it holds |
|---|---|
| `contracts/openapi.yaml` | OpenAPI 3.1, base path `/api/finance/v1`, API version 1.0.0: 97 operations, problem-code catalogue `components.x-problem-codes`, institution-iam task types `components.x-task-types`, exception types `components.x-exception-types`, usage meters `components.x-usage-meters`, Prometheus metrics `components.x-metrics`, `x-callers` per operation |
| `contracts/events/MoneyPosted.json`, `PeriodClosed.json`, `CapitalBreach.json`, `LiquidityBreach.json` | One JSON Schema 2020-12 per event, `allOf` the smss-chassis §18.3 envelope (CC-001), `event_version` 1, `source` finance |
| `contracts/events/examples/*.example.json` | One example per event; each validates against its schema |
| `contracts/reporting-view.yaml` | D-09 reporting view version 1: 25 tenant tables without payee or lender names, narratives, descriptions, statement references, account numbers, user ids or attachments |

### Conventions (summary of `info.description`)

- Tenant from the token only; a body (JSON or multipart metadata) carrying `mfi_id` is refused `400 MFI_ID_NOT_ACCEPTED`.
- `Idempotency-Key` on every state-changing POST / PATCH (not on `POST /events`); `If-Match` (row_version ETag) on every PATCH; commands guarded by status (`409 INVALID_TRANSITION`).
- No DELETE anywhere; no PUT / PATCH / DELETE operation on journals (FR-FIN-013; an unsupported method gets the smss-chassis framework 405, not a finance code). Corrections are reversal + replacement under maker-checker.
- Money as two-decimal strings (`Money` ≥ 0, `SignedMoney` for balances and differences), books in TZS only (`currency: TZS`), rates as decimal-fraction strings. Value date, posting date and accounting period are separate fields on every journal, line and event.
- Every regulatory or [Default] value comes from rule-engine `POST /evaluate` and is stored and returned as `RuleRef` (rule key + version); the contract fixes no value.
- Maker-checker through institution-iam `POST /tasks` with types `finance.<action>` (`components.x-task-types`); the command answers `202` with the pending request; `institution.TaskDecided` is re-checked (tenant, task id, still pending, approver ≠ maker or earlier approver, guard) before acting. finance has no decide operation, so the user-facing `403 SOD_VIOLATION` comes from institution-iam `POST /tasks/{id}:decide`.
- Not maker-checker: period close (the finance lead who starts `POST /periods/{periodId}:close` with MFA is the FR-FIN-050 approval; SHARED-CORE §3.2 gives the finance lead C/A on period close; no task, no approver ≠ maker check) and the opening trial balance import (approved in migration-service before promotion, D-18; commit posts the opening journal in the same call).
- Lists: cursor pagination `?limit&cursor`, response `{items, next_cursor}`, explicit filters (G8).

### Endpoints (CC-010)

| Area | Operations | Requirements |
|---|---|---|
| Chart of accounts | GET /gl/chart-template; GET/POST /gl/accounts; GET/PATCH /gl/accounts/{accountId}; POST /gl/accounts/{accountId}:deactivate; template applied to a new MFI on its first `institution.MfiStatusChanged` (normally `reason_code` ADMITTED) through `POST /events`, once per MFI | FR-FIN-001, 002 |
| Ledger | GET /gl/trial-balance?period=&branch_id&level&include_zero; GET /gl/accounts/{accountId}/ledger | FR-FIN-003, 050, 053 |
| Attachments | POST /attachments (multipart, stored through documents) | FR-FIN-014, 060 |
| Journals | GET /journals; POST /journals (manual, 202); GET /journals/{journalId}; POST /journals/{journalId}:reverse (202); GET /journal-requests; GET /journal-requests/{requestId} | FR-FIN-011, 013, 014, 051 |
| Posting rules | GET/POST /posting-rules; GET /posting-rules/{ruleId}; GET/POST /posting-rules/{ruleId}/versions; GET /posting-rules/{ruleId}/versions/{version} | FR-FIN-010 |
| Pending postings | GET /pending-postings; GET /pending-postings/{id}; POST …:retry; POST …:request-close-approval (202, raises the approval request) | FR-FIN-012 |
| Bank accounts | GET/POST /bank-accounts; GET/PATCH /bank-accounts/{bankAccountId} | FR-FIN-020 |
| Statements | POST /statements:import (multipart upload MT940 / CSV / XLSX, or JSON fetch through integration-hub StatementFetch); GET /statements; GET /statements/{statementId}; GET /statements/{statementId}/lines | FR-FIN-020 |
| Reconciliation | GET /reconciliation-items; GET …/{reconItemId}; POST …:assign, :match, :approve-open (202); GET /reconciliation-matches; GET …/{matchId}; POST …:unlock (202) | FR-FIN-021, 023 |
| Daily controls | GET/POST /control-runs; GET /control-runs/{runId}; POST /control-runs/{runId}/results/{resultId}:approve-open (202) | FR-FIN-022, 023 |
| Provisioning | GET /provision-rates; GET/POST /provision-runs; GET /provision-runs/{id}; GET /provision-runs/{id}/lines | FR-FIN-030, 031 |
| Capital and liquidity | GET/POST /capital-snapshots; GET …/{snapshotId}; GET/POST /liquidity-snapshots; GET …/{snapshotId}; GET /liquidity/maturity-profile; GET /capital/distribution-status; GET /capital-restoration-cases; GET/PATCH …/{caseId}; POST …:submit-plan, :close (202) | FR-FIN-040, 041, 042, 061 |
| Periods and close | GET /periods; GET /periods/{periodId}; POST /periods/{periodId}:close (regular and adjustment periods; finance lead with MFA); POST /periods/{periodId}:reopen (always `409 PERIOD_REOPEN_NOT_ALLOWED`); GET /periods/{periodId}/close-runs; GET /close-runs/{closeRunId}; POST /close-runs/{closeRunId}:recheck; GET /financial-years; GET /financial-years/{year}; POST /financial-years/{year}:close (202) | FR-FIN-050, 051, 052 |
| Financial statements | GET/POST /financial-statements (no side effect on periods; status `final` derived for a set from the closed adjustment period); GET /financial-statements/{id}; GET/POST /financial-statements/{id}/exports (XLSX, PDF through documents) | FR-FIN-053 |
| Vouchers | GET/POST /vouchers (202); GET /vouchers/{voucherId}; POST /vouchers/{voucherId}:reverse (202) | FR-FIN-060 |
| Borrowings | GET/POST /lenders; GET/PATCH /lenders/{lenderId}; GET/POST /funding-facilities; GET/PATCH /funding-facilities/{facilityId}; GET/POST …/{facilityId}/drawdowns (202); GET/POST …/{facilityId}/repayments (202) | FR-FIN-061 |
| Imports | POST /imports/{entity}?mode=dry-run\|commit (entity `opening-trial-balance`: one call carries the whole trial balance, commit posts the opening journal synchronously; `bank-accounts`); GET /imports/{entity}/{importId} | D-18 |
| Event inbox | POST /events (smss-chassis inbox, cdc-relay only) | D-30 |

Maker-checker (`components.x-task-types`): `finance.journal.manual`, `finance.journal.control-account` (second finance-lead approval, FR-FIN-014), `finance.journal.adjustment` + `finance.journal.adjustment-ceo` (FR-FIN-051), `finance.journal.correction`, `finance.posting-rule.activate`, `finance.pending-posting.approve-for-close`, `finance.recon-item.approve-open`, `finance.recon-match.unlock`, `finance.control-result.approve-open`, `finance.year.close`, `finance.voucher.approve`, `finance.voucher.reverse`, `finance.restoration-plan.approve`, `finance.restoration-case.close`, `finance.borrowing.drawdown`, `finance.borrowing.repayment`.

### Problem codes

Catalogue in `components.x-problem-codes` (status, when, source). Chassis codes (`VALIDATION_FAILED`, `IDEMPOTENCY_*`, `IF_MATCH_REQUIRED`, `VERSION_CONFLICT`, `INVALID_TRANSITION`, `RULE_BLOCKED`, `MFA_REQUIRED`, `DOWNSTREAM_UNAVAILABLE`, …), institution-iam codes (`MFI_READ_ONLY`, `POSTING_NOT_ALLOWED`), documents codes passed through (`DOCUMENT_INFECTED`, `DOCUMENT_TOO_LARGE`, `CONTENT_HASH_MISMATCH`, `TEMPLATE_NOT_FOUND`, `RENDER_FAILED`) and the codes finance owns, among them:

| Requirement | Codes |
|---|---|
| FR-FIN-001, 002 | `ACCOUNT_CODE_EXISTS`, `ACCOUNT_CODE_INVALID`, `PARENT_ACCOUNT_INVALID`, `CONTROL_ACCOUNT_PROTECTED`, `ACCOUNT_HAS_BALANCE` |
| FR-FIN-010 | `POSTING_TEMPLATE_UNBALANCED`, `ACCOUNT_SELECTOR_INVALID`, `AMOUNT_EXPRESSION_INVALID`, `POSTING_RULE_CONFLICT` |
| FR-FIN-011, 013, 014 | `JOURNAL_UNBALANCED`, `ACCOUNT_INACTIVE`, `ACCOUNT_NOT_POSTABLE`, `ATTACHMENT_REQUIRED`, `ATTACHMENT_UNKNOWN`, `JOURNAL_ALREADY_REVERSED`, `JOURNAL_NOT_REVERSIBLE` |
| FR-FIN-012 | `PENDING_POSTING_STILL_FAILING` |
| FR-FIN-020, 021, 023 | `BANK_ACCOUNT_EXISTS`, `BANK_GL_ACCOUNT_INVALID`, `STATEMENT_FORMAT_INVALID`, `STATEMENT_MAPPING_MISSING`, `STATEMENT_ACCOUNT_MISMATCH`, `STATEMENT_FETCH_NOT_SUPPORTED`, `STATEMENT_NOT_AVAILABLE`, `MATCH_LOCKED`, `MATCH_AMOUNT_MISMATCH`, `CRITICAL_BREAK_NOT_APPROVABLE` |
| FR-FIN-030 | `CLASSIFICATION_NOT_FROZEN`, `PROVISION_ALREADY_POSTED` |
| FR-FIN-041 | `RESTORATION_PLAN_INCOMPLETE`, `CAPITAL_NOT_RESTORED` |
| FR-FIN-050–053 | `PERIOD_CLOSED`, `ADJUSTMENT_PERIOD_NOT_AVAILABLE`, `PERIOD_REOPEN_NOT_ALLOWED`, `PERIOD_NOT_ENDED`, `PREVIOUS_PERIOD_OPEN`, `YEAR_NOT_CLOSABLE`, `PERIOD_NOT_CLOSED` |
| FR-FIN-060 | `VOUCHER_ACCOUNT_INVALID`, `TAX_CODE_UNKNOWN` |
| FR-FIN-061 | `FOREIGN_BORROWING_BOT_REFERENCE_REQUIRED`, `FACILITY_NOT_ACTIVE`, `FACILITY_LIMIT_EXCEEDED`, `REPAYMENT_EXCEEDS_OUTSTANDING` |
| D-18 | `IMPORT_BATCH_TOO_LARGE`, `IMPORT_BATCH_INVALID`, `IMPORT_UNBALANCED`, `OPENING_BALANCE_EXISTS` |
| D-24 | `APPROVAL_PENDING` |

Each operation lists exactly the codes it can return in its `x-problem-codes`.

## Events this package publishes

| Event | Consumers | Key payload | Schema (CC-010) |
|---|---|---|---|
| finance.MoneyPosted | compliance-reporting | one per posted journal: journal id and no, kind, source event id and type, rule id / code / version, value date, posting date, period (id, code, kind), late_posting, currency TZS, totals, reversal / replacement links, lines (account code and type, control role, BoT mapping code (nullable, OI-04), branch, debit, credit, loan, product, channel, class) | `events/MoneyPosted.json` |
| finance.PeriodClosed | compliance-reporting | period (id, code, year, month, kind regular or adjustment, dates), close run, approving finance lead and MFA time, checklist, trial balance totals, counts of approved-open items, provision run, close pack document | `events/PeriodClosed.json` |
| finance.CapitalBreach | compliance-reporting, notifications | snapshot, business date, reg. 3 components, deductions (nullable), core capital, minimum capital and its rule ref, shortfall, ratio, tagging_complete, restoration case, deadline and its rule ref, dividend block | `events/CapitalBreach.json` |
| finance.LiquidityBreach | compliance-reporting, notifications | snapshot, business date, cash, bank balances, segregated collateral excluded, eligible securities, liquid assets, total assets, ratio, minimum ratio and its rule ref, shortfall, eligible_securities_tagging_complete | `events/LiquidityBreach.json` |

Breach events are emitted once per breach (transition into breach), never for the alert threshold (that is `exception.Raised` `CAPITAL_ALERT` / `LIQUIDITY_ALERT`) and never twice for a same-day rerun. All payloads are closed (`additionalProperties: false`); consumers still ignore unknown fields when a later minor adds one.

Also published with the smss-chassis schemas (CC-001), not redefined here:

- `exception.Raised` / `exception.Resolved` (`libs/smss-chassis/contracts/events/ExceptionRaised.json`, `ExceptionResolved.json`, D-04). Types [Default] in `components.x-exception-types`: `POSTING_FAILED` (financial), `RECON_CRITICAL_BREAK` (critical, blocks close), `RECON_CONTROL_FAILED` (financial), `STATEMENT_FETCH_FAILED` (operational), `CAPITAL_ALERT`, `LIQUIDITY_ALERT` (financial), `FINANCE_TASK_DECISION_REJECTED` (operational); owner role finance lead; SLA from the rule engine.
- `platform.UsageReported` (`libs/smss-chassis/contracts/events/UsageReported.json`, D-23). Meters [Default] in `components.x-usage-meters`: `journals.posted`, `statements.imported`, `statements.fetched` (tariff profile = integration-hub provider profile).
- Audit records through `audit_outbox` (smss-chassis audit library, D-03; audit record schema CC-004).

## Metrics this package exports

| Series | Type | Meaning | Source |
|---|---|---|---|
| `smss_postings_pending{mfi_id}` (Micrometer gauge `smss.postings.pending`) | gauge | Pending postings per MFI with status `open` or `pending_approval` (not yet posted and not approved to stay open), FR-FIN-012. Label `mfi_id` only, no other tenant or customer data | CR #8 (platform-compose#04 "Pending postings" panels, NFR-OPS-001); also in `components.x-metrics` |

## Events this package consumes

| Event | Producer | Key payload |
|---|---|---|
| institution.MfiStatusChanged | institution-iam | status, lifecycle status, posting_allowed, reason code (CC-003); the smss-chassis MFI status guard, and the first one for an MFI without a chart applies the chart-of-accounts template (FR-FIN-001) |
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

- rule-engine `POST /evaluate` (BR-FIN-*, BR-LSV-007, BR-LSV-008, BR-LSV-010 and the [Default] parameters listed in the OpenAPI `info.description`)
- integration-hub port StatementFetch `GET /statements?account&date` (CC-008)
- smss-loan-math (capital and liquidity, 15.8)
- documents `POST /documents` (attachments, statement files, close pack) and `POST /renders` (financial statements PDF) (CC-006)
- institution-iam `POST /tasks` (D-24), MFI record (minimum capital override, `posting_allowed`)
- Temporal (PeriodClose workflow)

## Open items (CC-010)

- **BoT mapping codes (OI-04, finance#03).** `bot_mapping_code` is nullable on accounts and in MoneyPosted lines until the BoT return templates arrive; `GET /gl/accounts?bot_mapping_missing=true` lists the gaps.
- **Capital component tagging (finance#13).** Which accounts make up each reg. 3 component and whether any deductions apply is not specified. Accounts carry a nullable `capital_component`; snapshots and CapitalBreach carry `deductions` (null until decided) and `tagging_complete`. Whether a change of these tags needs maker-checker is open; today it is an audited PATCH by the finance lead.
- **Eligible treasury bills and bonds (finance#14, reg. 47(2)).** Accounts carry a nullable `liquid_asset_class` (`eligible_securities`); which accounts qualify is a finance-lead / regulatory decision. Snapshots and LiquidityBreach carry `eligible_securities_tagging_complete`.
- **Rule-engine keys outside §4.2.** The fuzzy reference match threshold and the matching date window (finance#10), statement fetch time (FR-FIN-020), capital and liquidity alert thresholds, custody shortage receivable vs expense policy (finance#08), voucher tax codes and rates (finance#18), borrowing accrual convention (finance#19), ageing buckets (returned as `AgeBucket` {label, from_days, to_days, rule}) and maturity buckets (`MaturityProfile.buckets_rule`) are rule-engine parameters whose keys are not fixed yet (rule-engine CONTRACTS "Keys outside §4.2"). The contract carries only `RuleRef`; finance raises a change request to rule-engine from a finance service branch so rule-engine#03 seeds them. BR-LSV-007 provision rates are tightenable upward through rule-engine (FR-FIN-031), so finance exposes no rate-setting endpoint.
- **Borrowing accrual convention (finance#19).** `accrual_convention` is nullable (null = rule-engine default); day count and method are not specified. Facilities are TZS only (books are TZS only); foreign-currency borrowings are not supported in this version.
- **Voucher tax lines (finance#18).** Tax amounts come from the rule-engine rate of each tax code (`TAX_CODE_UNKNOWN` until the codes exist).
- **Usage meter list (finance#21, D-23).** `journals.posted`, `statements.imported`, `statements.fetched` are [Default] names to confirm with institution-iam.
- **Dividend declaration (finance#13).** SPEC has no dividend declaration function. finance publishes `GET /capital/distribution-status` (block as data: `distributions_allowed`, `reason_code`, rule ref) and owns no dividend operation, so it publishes no refusal code; which package declares dividends, reads the status and refuses (with its own code) is open.
- **Restoration plan submission to BoT.** FR-FIN-041 opens the case and the plan; how the approved plan reaches BoT (compliance-reporting return or institution-iam BoT submission) is not specified.
- **Subledger totals for daily controls (finance#11).** Whether loan and customer-liability subledger totals are built from events or read from a loan-servicing API is open; `ControlRun.subledger_source` names the source used. loan-servicing has not published its contract.
- **Posting accounts not given in §11.3 (finance#07, #08).** Insurer payable / commission, collateral-disposal costs and custody-shortage policy are posting-rule data (seeded later); no contract field depends on them.
- **Opening trial balance approval (D-18, finance#20).** finance adds no maker-checker task to the opening-balance import: the MFI approves the batch in migration-service before promotion (migration-service#08, FR-MIG-003) and promotion needs a synchronous commit. `mode=commit` posts the opening journal in the same call and returns `committed` with `journal_id`; one call carries the whole trial balance (one row per account and branch, well under the row cap), so a second commit is `409 OPENING_BALANCE_EXISTS`. The "maker-checked opening journal" of finance#20 is read as that migration-service approval.
- **Maker-checker on borrowings (contract choice, PO to confirm).** SPEC FR-FIN-061 does not demand maker-checker; the contract puts drawdowns and repayments (user-entered postings, like vouchers) under maker-checker.
- **Adjustment period close.** The 13th period closes only through the same gated `POST /periods/{periodId}:close` (finance lead with MFA, checklist: adjustment journals decided, trial balance balanced, finance-lead approval), which emits `finance.PeriodClosed` with `kind = adjustment`; `POST /financial-statements` has no side effect and a set is `final` only when generated from the closed adjustment period (finance#16, finance#17). Confirm with compliance-reporting that it handles `kind = adjustment`.
- **Period close approval (FR-FIN-050).** Read as one finance lead with MFA: SPEC asks for "finance lead approval with MFA", SHARED-CORE §3.2 gives the finance lead C/A on period close, and nothing in DECISIONS.md asks for a second person. The finance lead's MFA start is the approval (no institution-iam task, no approver ≠ maker check). finance#15 still says "(via institution-iam task)"; PO to confirm, and if a second person is wanted it becomes an additive task type.
- **Reopen operation.** `POST /periods/{id}:reopen` exists only to return the stable `PERIOD_REOPEN_NOT_ALLOWED` (FR-FIN-051); it has no 2xx response (one Redocly `operation-2xx-response` warning, accepted).
- **Producer contracts not published.** loan-servicing, collections, payment-tracker and exceptions-recon have not published their event schemas; the inbox list in `POST /events` follows CONTRACTS-INDEX and DECISIONS.md. CR #4 (exceptions.StatusChanged schema) is still open.
- **Task types.** institution-iam must register the `finance.<action>` task types (`components.x-task-types`) with their permissions (accountant makes, finance lead approves, CEO for the adjustment period); raised as a change request from a finance service branch.
- **G8 list endpoints.** No screen map exists in web-workspace#01 yet. The list / search endpoints and filters were derived from SPEC.md and the finance tickets; further filters can follow as additive changes when the map is published.
- **Contract test.** Schemas and validated example fixtures are published; the executable JUnit contract test lands in finance#02 against `contracts/events/examples/`.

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
