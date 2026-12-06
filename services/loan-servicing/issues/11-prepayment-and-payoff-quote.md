# 11: Part prepayment and payoff quote

**Requirements:** FR-LSV-024, FR-LSV-025

**What to build:** Money allocated to future principal reduces remaining instalment amounts while keeping maturity (or shortens tenor when the product says so), producing a new schedule version, with no prepayment penalty. A payoff quote is available at any time for web, DFA and API: principal outstanding plus interest accrued to the quote date plus due fees and penalties, valid until a stated date.

**Blocked by:** #04 Repayment allocation in strict order (including partial payments); #05 Nightly daily interest accrual per branch; #09 Immutable schedule versions and reschedule (due dates only); smss-loan-math#02 Schedule generation (reducing balance: annuity, equal principal, actual/365, financed fees); smss-loan-math#06 Payoff quote

**Status:** ready-for-agent

- [ ] FR-LSV-024: Given a part prepayment, then by default remaining instalments are reduced and maturity kept; for a product set to shorten tenor, the tenor shortens instead; a new schedule version is created; no prepayment penalty or early-settlement fee is ever charged (BR-LSV-003; LC-02).
- [ ] FR-LSV-025: Given a quote date D, the payoff quote = principal outstanding + interest accrued to D + due fees and penalties, with no interest for the remaining term, and states a valid-until date (validity period from rule engine, rule key + version recorded).
- [ ] Payoff quote endpoint passes cross-MFI isolation; tests named after requirement IDs; ≥90 % line coverage on service package.
