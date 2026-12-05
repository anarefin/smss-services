# 01: Publish the finance contract

**Requirements:** None directly (contract for all FR-FIN requirements; D-09, D-18)

**What to build:** Publish the full finance OpenAPI and event schemas before implementation so compliance-reporting, notifications, migration-service and web-workspace can code against stubs. This covers the key ledger endpoints (trial balance, manual journals, statement import, period close) and the rest derived from the SPEC: chart of accounts, posting rules, pending postings, reconciliation items and controls, provisioning, capital and liquidity snapshots, vouchers, borrowings, financial statements and the bulk import API. It also covers the four published events and the reporting view.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI 3.1 under the finance base path includes GET /gl/trial-balance?period=, POST /journals (manual), POST /statements:import, POST /periods/{id}:close and POST /imports/{entity}?mode=dry-run|commit (opening trial balance, bank accounts)
- [ ] Derived endpoints are listed for chart of accounts, posting rules, journals and reversals, pending postings, reconciliation items and daily controls, provision runs, capital/liquidity snapshots and restoration cases, period/close runs, financial statements export, vouchers and borrowings
- [ ] Every state-changing POST/PATCH requires `Idempotency-Key`; every error is RFC 9457 problem+json with a stable code listed in the contract
- [ ] Money fields are decimal strings (NUMERIC(18,2), TZS); value date, posting date and accounting period are separate fields
- [ ] JSON Schemas for `finance.MoneyPosted`, `finance.PeriodClosed`, `finance.CapitalBreach`, `finance.LiquidityBreach` in the §18.3 envelope, each with a contract test
- [ ] Reporting view column list published (D-09)
- [ ] Delivered in a `contracts/finance/CC-NNN-...` branch with a CONTRACT-CHANGES ledger section and one PENDING line per consumer (compliance-reporting, notifications, migration-service, web-workspace); CONTRACTS-INDEX updated
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
