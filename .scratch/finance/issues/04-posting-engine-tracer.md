# 04: Posting engine tracer: LoanActivated to balanced journal

**Requirements:** FR-FIN-011, FR-FIN-003

**What to build:** When `loan.LoanActivated` arrives, finance finds the matching posting rule (seeded as data) and creates one balanced posting group. The group links to the source event and carries the value date, posting date, accounting period and branch on every line. Finance then publishes `finance.MoneyPosted`. A replayed event never posts twice. Inter-branch movements post through inter-branch accounts that net to zero at MFI level. This is the tracer that every later posting rule plugs into.

**Blocked by:** #03 Chart of accounts template and control accounts; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Flyway creates posting rule, journal, journal line and period tables; each has `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-FIN-011: A database constraint rejects any journal whose sum of debits ≠ sum of credits (test proves the database, not only the code, refuses it)
- [ ] FR-FIN-011: (mfi_id, source_event_id, rule_id) is unique; Given the same LoanActivated delivered twice, when processed, then exactly one journal exists
- [ ] FR-FIN-011: Each journal carries source_event_id, rule_id, value date, posting date and accounting period as separate fields
- [ ] FR-FIN-003: Every journal line carries a branch; Given a movement between two branches, when posted, then inter-branch account lines net to zero at MFI level
- [ ] §11.3 LoanActivated (mobile money payout): Dr loans receivable – current (gross principal); Cr payout clearing – mobile money (net paid), fee income – processing (upfront deducted fees), cash collateral liability (if deducted); golden-vector test
- [ ] Journal and `finance.MoneyPosted` outbox row saved in the same transaction; amounts as BigDecimal / NUMERIC(18,2) in TZS
- [ ] Tests named after FR-FIN-011 and FR-FIN-003; ≥90 % line coverage on the service package
