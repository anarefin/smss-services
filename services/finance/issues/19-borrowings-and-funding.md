# 19: Borrowings and funding facilities

**Requirements:** FR-FIN-061

**What to build:** Finance registers lenders and facilities, records drawdowns and repayment schedules, and accrues interest on borrowings into the GL. The maturities feed liquidity maturity reporting. A foreign borrowing cannot be registered without a BoT submission reference.

**Blocked by:** #04 Posting engine tracer: LoanActivated to balanced journal

**Status:** ready-for-agent

- [ ] Flyway creates lender, facility, drawdown and repayment schedule tables; each `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-FIN-061: Given a foreign facility without a BoT submission reference (FR-INS-013), when registered, then it is refused with problem+json (stable code)
- [ ] FR-FIN-061: Drawdowns and repayments post balanced journals; interest accrues daily into the GL
- [ ] FR-FIN-061: Facility maturities are exposed for the liquidity maturity report
- [ ] State-changing POSTs require Idempotency-Key; tests named after FR-FIN-061; ≥90 % line coverage on the service package
- [ ] Open question: interest accrual convention for borrowings (day count, method) is not specified
