# 01: Publish the collections contract (OpenAPI, event schemas, reporting view)

**Requirements:** None (contract publication; enables every later ticket and all consumers)

**What to build:** Consumers (loan-servicing, finance, aml, notifications, compliance-reporting, exceptions-recon, customer-origination, institution-iam, dfa-mobile, web-workspace) can code against a merged, linted collections contract before any implementation exists. The contract covers every collections endpoint under the `/api/collections/v1` base path, every event collections publishes in the §18.3 envelope, the DFA sync push/pull payload schemas agreed with dfa-mobile, and the reporting view column list. It is delivered through the contract-change branch flow with a ledger entry per consumer.

**Blocked by:** platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository

**Status:** ready-for-agent

- [ ] Delivered on a `contracts/collections/CC-NNN-...` branch that touches only the collections contract folder, the package CONTRACTS.md, the contracts index and a new CC ledger section with one `PENDING` line per consumer; merged to main before any collections code depends on it.
- [ ] OpenAPI 3.1 file covers the key endpoints: due lists (by officer and date), branch receipts and receipt reversal, DFA sync push and pull (with per-entity cursors), hand-overs, follow-up contacts, recovery notices; plus the decision additions: branch-day close readiness (D-20) and officer pending-sync (D-22).
- [ ] OpenAPI also derives the remaining endpoints SPEC.md needs (centre meetings and attendance, suspense link/refund, held-receipt decision, custody balance, follow-up cases, external collectors and assignments, rebuilt receipts, DFA photo chunk upload) — each marked as derived, no invented fields beyond SPEC/DECISIONS vocabulary.
- [ ] The withdrawn provider webhook endpoint (D-05) is absent.
- [ ] Every state-changing POST/PATCH declares a required `Idempotency-Key` header; every error response is RFC 9457 problem+json with a stable error-code catalogue documented in the file.
- [ ] JSON Schemas (§18.3 envelope) published for: PaymentReceived (incl. payer identity, D-02), CashHandedOver, CustodyDifference, RecoveryNoticeIssued, ReceiptSuspended, SuspenseResolved, SuspenseRefunded, BankDepositRecorded, AttendanceSummarised.
- [ ] Money fields are decimal strings/NUMERIC(18,2) semantics, never floating point; value date, capture date and posting-related dates are separate fields.
- [ ] DFA sync payload schemas (command batch with client UUID, client timestamp, device sequence, GPS, payload; per-command result accepted/duplicate/rejected/held; delta sets with tombstones) reviewed and agreed with the dfa-mobile owner.
- [ ] Reporting view column list published (receipts, custody, hand-overs, follow-up cases, recovery notices) per D-09 and marked backward-compatible.
- [ ] Contract lint passes in CI.
- [ ] Sync push contract defines a versioned command envelope (commandType, commandId, clientUuid, schemaVersion, payload) and a catalogue of every DFA command type with its owning service (G4).
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
