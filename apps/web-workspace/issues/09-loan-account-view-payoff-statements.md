# 09: Loan account view, payoff quote and statements

**Requirements:** UI for FR-LSV-003, FR-LSV-025, FR-LSV-060, FR-LSV-061

**What to build:** Any permitted user opens a loan and sees its schedule (with versions), balances, arrears, DPD and classification, and its transaction history. They can get a payoff quote for a chosen date, download monthly and closing statements, and request a settlement declaration. All figures come from loan-servicing. The UI never computes money.

**Blocked by:** #02 BFF and SPA skeleton: sign-in, role-aware shell, bilingual formats; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Loan view shows schedule lines (number, due date, principal, interest, fees, status) with schedule versions read-only.
- [ ] Payoff quote for a chosen date calls the payoff endpoint and shows the quote date and validity.
- [ ] Monthly statement and closing statement download; settlement declaration request carries an `Idempotency-Key`; downloads are audited exports (#03).
- [ ] Single-record loan screen p95 under 1.5 s and transaction list under 2 s on the Compose stack (NFR-PERF-001 budget checked in #24).
