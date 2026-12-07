# 01: Publish the finance contract

**Requirements:** None directly (contract for all FR-FIN requirements; D-09, D-18)

**What to build:** Publish the full finance OpenAPI and event schemas before implementation so compliance-reporting, notifications, migration-service and web-workspace can code against stubs. This covers the key ledger endpoints (trial balance, manual journals, statement import, period close) and the rest derived from the SPEC: chart of accounts, posting rules, pending postings, reconciliation items and controls, provisioning, capital and liquidity snapshots, vouchers, borrowings, financial statements and the bulk import API. It also covers the four published events and the reporting view.

**Blocked by:** None (can start immediately)

**Status:** done

- [x] OpenAPI 3.1 under the finance base path includes GET /gl/trial-balance?period=, POST /journals (manual), POST /statements:import, POST /periods/{id}:close and POST /imports/{entity}?mode=dry-run|commit (opening trial balance, bank accounts)
  - `contracts/openapi.yaml` (CC-010): 97 operations under `/api/finance/v1`, including `GET /gl/trial-balance?period=`, `POST /journals`, `POST /statements:import` (multipart upload or JSON hub fetch), `POST /periods/{periodId}:close` and `POST /imports/{entity}?mode=dry-run|commit` for `opening-trial-balance` and `bank-accounts` with `GET /imports/{entity}/{importId}`.
- [x] Derived endpoints are listed for chart of accounts, posting rules, journals and reversals, pending postings, reconciliation items and daily controls, provision runs, capital/liquidity snapshots and restoration cases, period/close runs, financial statements export, vouchers and borrowings
  - Tags Chart of accounts, Ledger, Attachments, Journals (incl. `:reverse`, journal requests), Posting rules (versions), Pending postings (`:retry`, `:request-close-approval`), Bank accounts, Statements, Reconciliation (items, matches, `:match`, `:approve-open`, `:unlock`), Daily controls (runs, results `:approve-open`), Provisioning (rates, runs, lines), Capital and liquidity (snapshots, restoration cases, distribution status, maturity profile), Periods and close (close runs, `:recheck`, `:reopen` refused, year-end), Financial statements (exports), Vouchers, Borrowings (lenders, facilities, drawdowns, repayments).
- [x] Every state-changing POST/PATCH requires `Idempotency-Key`; every error is RFC 9457 problem+json with a stable code listed in the contract
  - `IdempotencyKey` required on every state-changing POST / PATCH (not on `POST /events`), If-Match on every PATCH, body `mfi_id` refused `400 MFI_ID_NOT_ACCEPTED`; problem+json catalogue `components.x-problem-codes` (73 codes, each used by at least one operation) and per-operation `x-problem-codes`.
- [x] Money fields are decimal strings (NUMERIC(18,2), TZS); value date, posting date and accounting period are separate fields
  - `Money` / `SignedMoney` two-decimal strings, `currency: TZS` on journals, trial balances and events; `value_date`, `posting_date` and `period` separate on journals, lines, ledger entries and `finance.MoneyPosted`.
- [x] JSON Schemas for `finance.MoneyPosted`, `finance.PeriodClosed`, `finance.CapitalBreach`, `finance.LiquidityBreach` in the §18.3 envelope, each with a contract test
  - `contracts/events/{MoneyPosted,PeriodClosed,CapitalBreach,LiquidityBreach}.json` (`allOf` the chassis envelope, CC-001) with `events/examples/*.example.json`, each validated against its schema (plus negative checks: unknown field, wrong type or source, money as JSON number). Schemas + validated example fixtures published now; the executable JUnit contract test lands in finance#02 against `contracts/events/examples/`.
- [x] Reporting view column list published (D-09)
  - `contracts/reporting-view.yaml`, view_version 1: 25 tenant tables (accounts, periods, journals and lines, rule versions, pending postings, bank accounts, statements and lines, matches, items, control results, provisioning, capital and liquidity snapshots, restoration cases, close runs, financial years, vouchers and tax lines, lenders, facilities, drawdowns, repayments) without payee or lender names, narratives, statement references, account numbers, user ids or attachments.
- [x] Delivered in a `contracts/finance/CC-NNN-...` branch with a CONTRACT-CHANGES ledger section and one PENDING line per consumer (compliance-reporting, notifications, migration-service, web-workspace); CONTRACTS-INDEX updated
  - Branch `contracts/finance/CC-010-publish-finance`; CONTRACT-CHANGES.md CC-010 with 9 PENDING lines (cdc-relay, compliance-reporting, exceptions-recon, institution-iam, migration-service, notifications, platform-compose, qa-e2e, web-workspace); CONTRACTS-INDEX.md Published line, New APIs rows and event schema references; CR #8 resolved.
- [x] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
  - G8 list / search endpoints with `?limit&cursor` and explicit filters derived from SPEC.md and the finance tickets, because web-workspace#01 has no screen map yet (open item in CONTRACTS.md).
