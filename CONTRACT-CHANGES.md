# Contract change ledger

The single record of every **published** contract change and of which consuming services have adopted it. Every agent session reads this file at start (see `developer-guide.md` §5–6). "Service" here means any unit in the root `CLAUDE.md` table, including the libraries, `deploy/`, the apps and `tests/e2e`.

- Asking for a change is a different thing: a consumer that needs something new adds a row to `contracts/CHANGE-REQUESTS.md`. The owner turns that request into a CC here.
- `contracts/CONTRACTS-INDEX.md` and `contracts/<owner>/` always show the **current** contract. This file shows **what changed, when, and who still has to adopt it**.

## Rules

1. **What counts as a contract change:** any change to an OpenAPI path, method, request/response field, status or error code; any event name, schema field or semantics; any reporting view; any change to an idempotency, tenancy or auth header contract.
2. **ID:** `CC-NNN`, the next free number on `main`. If two contract branches take the same number, the one merged second renumbers when it rebases.
3. **Who edits what:**
   - The **owner** service adds the summary row and the `### CC-NNN` section, in a contract branch `contracts/<owner>/CC-NNN-short-name` that merges to `main` before any code that depends on it.
   - A **consumer** service changes **only its own checklist line** (`- [ ] <service>: …`) in its own service branch. It never edits another line, the summary row or the description.
   - The owner (or you, as orchestrator) sets the summary `Status` to `ADOPTED` once every consumer line is `DONE` or `N/A`.
4. **Compatibility:**
   - The default is `ADDITIVE`: new optional fields or new endpoints/events. Consumers must ignore unknown fields.
   - `BREAKING` means a removed or renamed field, a changed type or meaning, or a removed endpoint. It needs a new version (a `/v2/...` path or an event `schemaVersion` bump). The owner serves old and new versions side by side until every consumer is `DONE`. Removing the old version is a separate `DEPRECATION` CC.
   - If the change alters a decision, add a `DECISIONS.md` entry in the same MR. `DECISIONS.md` wins.
5. **Append-only:** never delete or rewrite a past CC section. Correct a mistake with a new CC that references the old one.

**CC status:** `PROPOSED` (branch open, not merged) → `PUBLISHED` (merged to `main`, consumers pending) → `ADOPTED` (all consumers `DONE`/`N/A`) → `CLOSED` (for a deprecation: old version removed).

**Consumer status:** `PENDING` → `IN-PROGRESS` → `DONE`, or `N/A` (with a reason).

## Summary

| CC | Date | Owner | Contract (API / event + file) | Kind | Version | Source (CR #, D-xx, req ID) | Status |
|---|---|---|---|---|---|---|---|
| CC-000 | 2026-12-05 | loan-servicing | `loan.RepaymentAllocated` — `contracts/loan-servicing/events/RepaymentAllocated.json` | ADDITIVE | 1.0 → 1.1 | EXAMPLE | EXAMPLE |

## Changes

<!-- Append new sections at the end. Copy the CC-000 template. Keep one checklist line per consumer service, in the format "- [ ] <service>: STATUS — <branch or commit> — <note>". -->

### CC-000 — EXAMPLE: add `penaltyPortion` to `loan.RepaymentAllocated`

> **This is a format example, not a real change.** Copy it for new entries; do not adopt it.

- **Owner:** loan-servicing
- **Contract file(s):** `contracts/loan-servicing/events/RepaymentAllocated.json`
- **Kind / version:** ADDITIVE, schema 1.0 → 1.1
- **Source:** CR #— / req FR-LSV-0xx
- **Contract MR:** `contracts/loan-servicing/CC-000-penalty-portion` (!—)
- **What changed:** new optional field `penaltyPortion` (Money, NUMERIC(18,2) as string) in the allocation split. Existing fields unchanged.
- **What consumers must do:** read `penaltyPortion` when present and treat it as 0 when absent (for example, finance posts it to the penalty income GL line).
- In a real entry, each `<consumer-service-x>` is a name from the root `CLAUDE.md` table, e.g. `finance`.
- **Old version removal (BREAKING only):** n/a

**Consumer adoption**

- [ ] <consumer-service-a>: PENDING — — —
- [ ] <consumer-service-b>: IN-PROGRESS — finance/FR-FIN-020-penalty-gl — —
- [x] <consumer-service-c>: DONE — a1b2c3d — —
- [x] <consumer-service-d>: N/A — — does not use the split
