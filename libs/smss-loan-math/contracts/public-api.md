# smss-loan-math public API (0.10.0)

smss-loan-math has no HTTP API and publishes no events. Its contract is (1) the public Java API of
the artifact `com.smss:smss-loan-math` and (2) the golden-vector bundle `golden-vectors.json` with
its JSON Schema `golden-vectors.schema.json` (D-17). Services pin a version in their own catalog
(`services/<name>/gradle/smss.versions.toml`, template `gradle/templates/service.versions.toml`)
and declare it by coordinates, never as `project(":libs:smss-loan-math")` (D-16, D-17).

- Signature baseline: `public-api.txt` (generated, checked by `ApiCompatibilityTest`).
- Changes, upgrade notes and compatibility rules: `libs/smss-loan-math/CHANGELOG.md`.
- Pure Java (JDK only): no runtime dependencies, no I/O, no clock, no logging. Every entry point is a
  static pure function of its request.

## Artifacts (all versioned together)

| Coordinates | Content | For |
|---|---|---|
| `com.smss:smss-loan-math:<version>` | Library jar; also carries `META-INF/smss-loan-math/golden-vectors.json` and `golden-vectors.schema.json` (paths in `LoanMathInfo`) | loan-servicing, customer-origination, migration-service, finance, compliance-reporting, collections |
| `com.smss:smss-loan-math:<version>:golden-vectors@json` | The golden-vector bundle as its own file (`smss-loan-math-<version>-golden-vectors.json`) | dfa-mobile (Kotlin port), any non-JVM reader |
| `com.smss:smss-loan-math:<version>:golden-vectors-schema@json` | JSON Schema 2020-12 of the bundle (`smss-loan-math-<version>-golden-vectors-schema.json`) | same |

The bundle's `library.version` always equals the artifact version. Its source of truth is
`libs/smss-loan-math/contracts/golden-vectors.json`.

## Conventions (§15 preamble)

| Topic | Rule | Type |
|---|---|---|
| Money | TZS as an exact decimal at NUMERIC(18,2): scale 2, at most 16 integer digits. Construction never rounds: more decimals or more digits is rejected with `LOAN_MATH_INVALID_AMOUNT`. No binary floating point anywhere in the library (build guard `LibraryGuardsTest`). | `Amount` |
| Posting | Every posted amount is whole shillings, rounded half-up (`Amount.postedFrom(exact)`, `roundedToShilling()`). Intermediate values (for example accruals at 6 decimals) are `BigDecimal`. | `Amount` |
| Product rounding | Rounding to a product unit (instalment amount, [Default] TZS 100) is half-up to a multiple of a caller-supplied unit: `roundedHalfUpTo(unit)`. | `Amount` |
| Rates | Nominal annual rates as decimal fractions at NUMERIC(9,6): 36 % is `0.360000`. More than 6 decimals, more than 3 integer digits or negative is rejected with `LOAN_MATH_INVALID_RATE`. | `AnnualRate` |
| Parameters | Every regulatory or **[Default]** value (rounding unit, unpaid tolerance τ, classification bands, provision rates, materiality, minimum capital, EAR method, allocation order) is a `RuleValue<T>` input carrying the rule-engine key and version. The library holds no such constant (build guard `LibraryGuardsTest`). | `RuleValue` |
| Echo | Every result record has `parametersUsed()`: the `RuleValue`s it was calculated with, so the caller records rule key and version on the decision. Callers also record `LoanMathInfo.version()`. | all results |
| Errors | Invalid inputs throw `LoanMathInputException` with a stable `code()`; an entry point whose calculation has not landed throws `NotYetImplementedException` naming the delivering ticket. Nothing returns a placeholder value. | |
| JSON form | Money and rates in the golden vectors (and any caller JSON) are plain decimal strings: `"184600.00"`, `"0.360000"`. | |

## Stability levels

| Level | Meaning |
|---|---|
| STABLE | Implemented. Signatures change only in a new MAJOR version. |
| UNIMPLEMENTED | Entry point and request/result shapes published so callers can code against them now. Every call throws `NotYetImplementedException` naming the delivering ticket and the library version. The shapes may still change in the MINOR release that implements them (no caller can rely on a result that was never returned); from then on they are STABLE. |

## Capabilities and entry points (§15)

| § | Capability | Entry point | Stability | Delivering ticket | Consumers |
|---|---|---|---|---|---|
| 15.1 | Schedule generation (reducing balance) | `ScheduleGenerator.generate(ScheduleRequest) -> Schedule` | STABLE (0.2.0) | smss-loan-math#02 | customer-origination, loan-servicing, migration-service, DFA |
| 15.2 | Daily accrual with due-date true-up | `DailyAccrual.accrue(AccrualRequest) -> AccrualResult` | STABLE (0.3.0) | smss-loan-math#03 | loan-servicing |
| 15.3 | Back-dated payment recalculation | `BackDatedRecalculation.recalculate(RecalculationRequest) -> RecalculationResult` | STABLE (0.10.0) | smss-loan-math#09 | loan-servicing |
| 15.3 | Late penalty for a loan-day (supporting, FR-LSV-011 calculation, G7) | `LatePenalty.charge(PenaltyRequest) -> PenaltyResult` | STABLE (0.8.0) | smss-loan-math#08 | loan-servicing, migration-service, back-dated recalculation |
| 15.3 | Repayment allocation waterfall (supporting, BR-LSV-002 / FR-LSV-020 calculation, G7) | `RepaymentAllocation.allocate(AllocationRequest) -> AllocationResult` | STABLE (0.8.0) | smss-loan-math#08 | loan-servicing, migration-service, back-dated recalculation |
| 15.4 | Days past due | `DaysPastDue.compute(DpdRequest) -> DpdResult` | STABLE (0.4.0) | smss-loan-math#04 | loan-servicing, collections, migration-service, DFA |
| 15.5 | Classification, provisioning, portfolio ratios | `PortfolioQuality.classify / provision / portfolioAtRisk` | STABLE (0.5.0) | smss-loan-math#05 | loan-servicing, finance, compliance-reporting |
| 15.6 | Effective annual rate | `EffectiveAnnualRate.compute(EarRequest) -> EarResult` | STABLE (0.6.0) | smss-loan-math#07 | customer-origination |
| 15.7 | Payoff quote | `PayoffQuote.quote(PayoffRequest) -> Payoff` | STABLE (0.7.0) | smss-loan-math#06 | loan-servicing, DFA |
| 15.8 | Capital and liquidity | `CapitalAndLiquidity.liquidAssetsRatio / coreCapital` | STABLE (0.9.0) | smss-loan-math#10 | finance, compliance-reporting |

## Types

| Type | Kind | Stability | Ticket | Notes |
|---|---|---|---|---|
| `com.smss.loanmath.Api` | annotation | STABLE | smss-loan-math#01 | Stability marker on every public type. |
| `com.smss.loanmath.Stability` | enum | STABLE | smss-loan-math#01 | STABLE, UNIMPLEMENTED. |
| `com.smss.loanmath.LoanMathInfo` | class | STABLE | smss-loan-math#01 | `version()`; classpath paths of the bundle and its schema. |
| `com.smss.loanmath.NotYetImplementedException` | exception | STABLE | smss-loan-math#01 | `capability()`, `ticket()`. |
| `com.smss.loanmath.LoanMathInputException` | exception | STABLE | smss-loan-math#01 | Stable `code()`: `LOAN_MATH_INVALID_AMOUNT`, `LOAN_MATH_INVALID_RATE`, `LOAN_MATH_INVALID_PARAMETER`, `LOAN_MATH_INVALID_TERMS` (0.2.0), `LOAN_MATH_NO_SOLUTION` (0.6.0) (more added additively). |
| `com.smss.loanmath.money.Amount` | record | STABLE | smss-loan-math#01 | Money, NUMERIC(18,2); posting and unit rounding half-up (`postedFrom(BigDecimal, Amount)` rounds once to a unit, 0.2.0); oversized input rejected before rescaling. |
| `com.smss.loanmath.money.AnnualRate` | record | STABLE | smss-loan-math#01 | Annual rate, NUMERIC(9,6). `DAYS_PER_YEAR` (0.11.0): the actual/365 day count, the one 365 divisor of schedule, accrual and penalty. |
| `com.smss.loanmath.param.RuleValue` | record | STABLE | smss-loan-math#01 | Rule-engine value with `ruleKey`, `ruleVersion`, `value`. |
| `com.smss.loanmath.schedule.ScheduleGenerator` | entry point | STABLE | smss-loan-math#02 | 15.1. |
| `com.smss.loanmath.schedule.ScheduleRequest` | record | STABLE | smss-loan-math#02 | Principal, rate, method, period basis, n, dates, financed fee, rounding unit (RuleValue). |
| `com.smss.loanmath.schedule.ScheduleMethod` | enum | STABLE | smss-loan-math#02 | ANNUITY, EQUAL_PRINCIPAL (no flat rate, BR-MEM-002). |
| `com.smss.loanmath.schedule.PeriodBasis` | enum | STABLE | smss-loan-math#02 | MONTHLY (r = R/12), FIXED_DAYS (r = R·d/365), ACTUAL_365. |
| `com.smss.loanmath.schedule.Schedule` | record | STABLE | smss-loan-math#02 | Instalment amount, lines, totals, parametersUsed. |
| `com.smss.loanmath.schedule.ScheduleLine` | record | STABLE | smss-loan-math#02 | Interest, principal, fee, instalment, balance after. |
| `com.smss.loanmath.accrual.DailyAccrual` | entry point | STABLE | smss-loan-math#03 | 15.2. |
| `com.smss.loanmath.accrual.AccrualRequest` | record | STABLE | smss-loan-math#03 | One loan-day; accrued-so-far at 6 decimals; scheduled interest on the due date. |
| `com.smss.loanmath.accrual.AccrualResult` | record | STABLE | smss-loan-math#03 | Daily accrual, posted amount, true-up. |
| `com.smss.loanmath.accrual.AccrualStop` | enum | STABLE | smss-loan-math#03 | NONE, LOSS, WRITTEN_OFF (FR-LSV-010). |
| `com.smss.loanmath.accrual.DatedAccrualStop` | record | STABLE | smss-loan-math#03 | New in 0.11.0: accrual stopped (LOSS or WRITTEN_OFF) from `effectiveFrom` on, that day included; `on(day)` gives the stop in force. Missing reason or date, or NONE → `LOAN_MATH_INVALID_TERMS`. Used by `PayoffRequest` and `RecalculationRequest`. |
| `com.smss.loanmath.recalculation.BackDatedRecalculation` | entry point | STABLE | smss-loan-math#09 | 15.3. V on or after the last processed date: `recalculated` false, nothing returned. Otherwise replays the loan day by day from the disbursement to the last processed date twice (with the payment and recomputed penalties; without it and with the posted penalties), composing `DailyAccrual`, `RepaymentAllocation`, `DaysPastDue` and `LatePenalty`, and returns only non-zero differences dated today with value date V. Since 0.11.0: accrual after maturity only when the caller's `accrueAfterMaturity` is true (then owed at once as interest of the last instalment); accrual stopped by `accrualStop` on every day and by `accrualStoppedFrom` from its date; the penalty cap applies within the caller's `capScope` (loan or instalment). Invalid terms, history or posted days → `LOAN_MATH_INVALID_TERMS`; missing `accrueAfterMaturity` or cap scope, invalid τ, order or penalty parameters → `LOAN_MATH_INVALID_PARAMETER`. |
| `com.smss.loanmath.recalculation.RecalculationRequest` | record | STABLE | smss-loan-math#09 | Payment with value date V, last processed date, posting date, accounting period (from finance), annual rate, accrual stop, schedule, history (net of reversals), posted days V..last, τ, penalty terms (null: no penalty) and allocation order as `RuleValue<List<AllocationStep>>` (shape changed in 0.10.0). 0.11.0 adds `accrualStoppedFrom` (`DatedAccrualStop`, null: none) and the required `accrueAfterMaturity` (`RuleValue<Boolean>`, no default); the 0.10.0 constructor is deprecated and its requests are rejected (`LOAN_MATH_INVALID_PARAMETER`). |
| `com.smss.loanmath.recalculation.BackDatedPayment` | record | STABLE | smss-loan-math#09 |  |
| `com.smss.loanmath.recalculation.LoanEvent` | record | STABLE | smss-loan-math#09 |  |
| `com.smss.loanmath.recalculation.LoanEventType` | enum | STABLE | smss-loan-math#09 | DISBURSEMENT, PAYMENT, FEE_CHARGED, PENALTY_CHARGED (REVERSAL removed in 0.10.0: pass the history net of reversals). |
| `com.smss.loanmath.recalculation.PostedDay` | record | STABLE | smss-loan-math#09 | Inputs only, never restated. |
| `com.smss.loanmath.recalculation.RecalculationResult` | record | STABLE | smss-loan-math#09 | Differences only; `parametersUsed()` echoes τ, the order, `accrueAfterMaturity` (0.11.0) and the five penalty values (cap scope since 0.11.0). |
| `com.smss.loanmath.recalculation.Adjustment` | record | STABLE | smss-loan-math#09 | Value date, posting date and accounting period kept separate. |
| `com.smss.loanmath.recalculation.AdjustmentComponent` | enum | STABLE | smss-loan-math#09 | INTEREST_ACCRUED, PENALTY (income over V..last: recomputed − posted); PRINCIPAL_DUE, INTEREST_DUE, FEE_DUE, PENALTY_DUE (owed at end of the last processed date, recalculated − as posted); OVERPAYMENT (unapplied money). PENALTY_DUE and OVERPAYMENT added in 0.10.0. |
| `com.smss.loanmath.recalculation.PenaltyTerms` | record | STABLE | smss-loan-math#09 | New in 0.10.0: grace days, basis, rate and cap as RuleValues, passed to `LatePenalty` each day. 0.11.0 adds the required `capScope` (`RuleValue<PenaltyCapScope>`); the 4-value constructor is deprecated and its terms are rejected (`LOAN_MATH_INVALID_PARAMETER`). |
| `com.smss.loanmath.recalculation.DayDpd` | record | STABLE | smss-loan-math#09 | Recomputed DPD for every day V..last processed date. |
| `com.smss.loanmath.dpd.DaysPastDue` | entry point | STABLE | smss-loan-math#04 | 15.4. DPD = max(0, as-of − due date of the oldest instalment with unpaid > τ). End-of-day semantics: unpaid amounts already reflect all same-day receipts. BR-LSV-004 (group loans) is not applied here; loan-servicing applies it on top. |
| `com.smss.loanmath.dpd.DpdRequest` | record | STABLE | smss-loan-math#04 | As-of date, instalments, τ (RuleValue, [Default] TZS 0, at most `DaysPastDue.MAX_UNPAID_TOLERANCE` = TZS 1,000 (§15.4, since 0.11.0), else `LOAN_MATH_INVALID_PARAMETER`). |
| `com.smss.loanmath.dpd.InstalmentDue` | record | STABLE | smss-loan-math#04 | |
| `com.smss.loanmath.dpd.DpdResult` | record | STABLE | smss-loan-math#04 | |
| `com.smss.loanmath.portfolio.PortfolioQuality` | entry point | STABLE | smss-loan-math#05 | 15.5. Class from caller DPD bands; provision = outstanding principal × class rate, half-up to shillings, total = sum; PAR(x) = principal with DPD > x ÷ total principal, 6-decimal fraction, 0 when the total is zero. Month-end freeze is loan-servicing's (FR-LSV-032). Write-off ratio, portfolio yield, operating expense ratio and repayment rate are not provided (no formula in the SPEC). |
| `com.smss.loanmath.portfolio.LoanClass` | enum | STABLE | smss-loan-math#05 | Ordered from best to worst. |
| `com.smss.loanmath.portfolio.ClassBand` | record | STABLE | smss-loan-math#05 | Bands come from the rule engine (BR-LSV-006 general, BR-LSV-008 housing); a band set must cover every DPD from 0 exactly once, ending in one open band, else `LOAN_MATH_INVALID_PARAMETER`. Housing DPD 0–90 (OI-03) is never assumed. |
| `com.smss.loanmath.portfolio.ClassificationRequest` | record | STABLE | smss-loan-math#05 | `restructuredHeldClass` (FR-LSV-042): the class does not improve below it; null when no hold applies. |
| `com.smss.loanmath.portfolio.ClassificationResult` | record | STABLE | smss-loan-math#05 |  |
| `com.smss.loanmath.portfolio.LoanExposure` | record | STABLE | smss-loan-math#05 |  |
| `com.smss.loanmath.portfolio.ProvisionRequest` | record | STABLE | smss-loan-math#05 | Provision rates per class (RuleValue, BR-LSV-007), fractions 0..1 with at most 6 decimals; every class provisioned needs a rate. |
| `com.smss.loanmath.portfolio.LoanProvision` | record | STABLE | smss-loan-math#05 |  |
| `com.smss.loanmath.portfolio.ProvisionResult` | record | STABLE | smss-loan-math#05 |  |
| `com.smss.loanmath.portfolio.LoanAtRisk` | record | STABLE | smss-loan-math#05 |  |
| `com.smss.loanmath.portfolio.ParRequest` | record | STABLE | smss-loan-math#05 | Thresholds x, for example 1, 30, 60, 90. |
| `com.smss.loanmath.portfolio.ParPoint` | record | STABLE | smss-loan-math#05 |  |
| `com.smss.loanmath.portfolio.ParResult` | record | STABLE | smss-loan-math#05 | `parametersUsed()` is empty: PAR takes no rule value. |
| `com.smss.loanmath.ear.EffectiveAnnualRate` | entry point | STABLE | smss-loan-math#07 | 15.6. Solves P_net = Σ CF_k ÷ (1 + i)^t_k; EAR = (1 + i)^m − 1; nominal = i × m. Method selectable via RuleValue (OI-16): `SRS_15_6_IRR` = `SRS-15.6-IRR`, unknown → `LOAN_MATH_INVALID_PARAMETER`. Exact decimal (DECIMAL128) bracketing + bisection, `TOLERANCE` 1E-12 per period, `MAX_ITERATIONS` 200. Cash flows below P_net or cap reached → `LOAN_MATH_NO_SOLUTION`; equal to P_net → 0. |
| `com.smss.loanmath.ear.EarRequest` | record | STABLE | smss-loan-math#07 | `forLoan(principal, chargesDeductedAtPayout, cashFlows, m, method)` (0.6.0): P_net = principal − every fee/premium deducted at payout. Fees/premiums paid with instalments are cash flows of their period; flows sharing a period add up. |
| `com.smss.loanmath.ear.CashFlow` | record | STABLE | smss-loan-math#07 | Period ≥ 1, amount ≥ 0. |
| `com.smss.loanmath.ear.EarResult` | record | STABLE | smss-loan-math#07 | Rates as decimal fractions at the rate convention's 6 decimals (since 0.11.0; 12 before): periodic rate half-up to 6 decimals, nominal (i × m) and EAR (half-up to 6 decimals) derived from it. `parametersUsed()` echoes the method. |
| `com.smss.loanmath.payoff.PayoffQuote` | entry point | STABLE | smss-loan-math#06 | 15.7. Payoff(D) = principal outstanding + interest overdue + §15.2 accrual from the last due date to D (posted to shillings; on the due date the scheduled interest, via the true-up) + fees and penalties due; total half-up to shillings. No future interest, no early-settlement fee (BR-LSV-003, LC-02). Since 0.11.0: nothing accrues (true-up included) from a `DatedAccrualStop`; D after `nextDueDate` (then the maturity date) adds §15.2 accrual after maturity only when the caller's `accrueAfterMaturity` is true. D before interestAccruedFrom, missing or negative input → `LOAN_MATH_INVALID_TERMS`; D after nextDueDate without `accrueAfterMaturity` → `LOAN_MATH_INVALID_PARAMETER`. |
| `com.smss.loanmath.payoff.PayoffRequest` | record | STABLE | smss-loan-math#06 | `interestOverdue` added in 0.7.0: interest of instalments already due and unpaid. 0.11.0 adds `accrualStop` (`DatedAccrualStop`, null: accrual runs) and `accrueAfterMaturity` (`RuleValue<Boolean>`, required when D is after `nextDueDate`); the 9-value constructor stays. |
| `com.smss.loanmath.payoff.Payoff` | record | STABLE | smss-loan-math#06 | Principal, interest overdue, interest accrued, fees, penalties, total; no early-settlement fee component. `parametersUsed()` echoes `accrueAfterMaturity` when given (0.11.0), otherwise empty. |
| `com.smss.loanmath.capital.CapitalAndLiquidity` | entry point | STABLE | smss-loan-math#10 | 15.8. Liquid assets ratio = (cash + bank balances excl. segregated collateral account + eligible T-bills and bonds) ÷ total assets, decimal fraction half-up to 6 decimals, 0.000000 when total assets are zero. Core capital = paid-up share capital + capital grants + reserves + retained earnings (may be negative), compared with the caller's minimum (BR-FIN-002). Missing/negative amount, or liquid assets + segregated account above total assets → `LOAN_MATH_INVALID_TERMS`; missing/negative minimum → `LOAN_MATH_INVALID_PARAMETER`. |
| `com.smss.loanmath.capital.LiquidityRequest` | record | STABLE | smss-loan-math#10 | Segregated collateral account is a separate input, never counted. |
| `com.smss.loanmath.capital.LiquidityResult` | record | STABLE | smss-loan-math#10 | `parametersUsed()` is empty. |
| `com.smss.loanmath.capital.CoreCapitalRequest` | record | STABLE | smss-loan-math#10 | Minimum capital (BR-FIN-002) as RuleValue. |
| `com.smss.loanmath.capital.CoreCapitalResult` | record | STABLE | smss-loan-math#10 | Surplus (positive) or shortfall (negative), `meetsMinimum` when ≥ 0. `parametersUsed()` echoes the minimum. |
| `com.smss.loanmath.penalty.LatePenalty` | entry point | STABLE | smss-loan-math#08 | Penalty for one loan-day: 0 while days late ≤ grace; otherwise basis × rate (÷ 365 for an annual rate), half-up once to whole shillings, limited to what the cap leaves after `chargedToDate`. Whether the agreement states a penalty (BR-COL-002) and freezes (deceased flag) are the caller's. |
| `com.smss.loanmath.penalty.PenaltyRequest` | record | STABLE | smss-loan-math#08 | Date, overdue amounts, days late, charged to date; grace days, basis, rate, cap as RuleValues (all echoed). |
| `com.smss.loanmath.penalty.OverdueAmounts` | record | STABLE | smss-loan-math#08 | Overdue principal, interest, fees; penalties are never a basis. |
| `com.smss.loanmath.penalty.PenaltyBasis` | enum | STABLE | smss-loan-math#08 | OVERDUE_PRINCIPAL, OVERDUE_PRINCIPAL_AND_INTEREST, OVERDUE_PRINCIPAL_INTEREST_AND_FEES. |
| `com.smss.loanmath.penalty.PenaltyRate` | record | STABLE | smss-loan-math#08 | Fraction (NUMERIC(9,6), ≥ 0) and period. |
| `com.smss.loanmath.penalty.PenaltyRatePeriod` | enum | STABLE | smss-loan-math#08 | PER_DAY, PER_ANNUM_ACTUAL_365. |
| `com.smss.loanmath.penalty.PenaltyCapScope` | enum | STABLE | smss-loan-math#09 | New in 0.11.0: LOAN (cap on the loan's total penalty), INSTALMENT (cap per instalment); the scope of `PenaltyRequest.chargedToDate` and of `PenaltyTerms.capScope`. |
| `com.smss.loanmath.penalty.PenaltyResult` | record | STABLE | smss-loan-math#08 | Basis amount, uncapped and charged penalty (separate from fees), charged after, within-grace and capped flags. |
| `com.smss.loanmath.allocation.RepaymentAllocation` | entry point | STABLE | smss-loan-math#08 | Fills the caller's steps strictly in order, oldest instalment first (due date, then number); a step not in the order is never filled; the remainder is returned as `overpayment`, never applied (FR-LSV-023). |
| `com.smss.loanmath.allocation.AllocationRequest` | record | STABLE | smss-loan-math#08 | Value date V, `currentDueThrough` (caller's current-due window end, ≥ V), payment, instalments, order (RuleValue, BR-LSV-002 / FR-LSV-020; no library default). |
| `com.smss.loanmath.allocation.AllocationStep` | enum | STABLE | smss-loan-math#08 | OVERDUE_/CURRENT_ × INTEREST, FEES, PENALTIES, PRINCIPAL, and FUTURE_PRINCIPAL. FR-LSV-020 "fees and penalties" is two steps; the caller orders them. |
| `com.smss.loanmath.allocation.AllocationComponent` | enum | STABLE | smss-loan-math#08 | INTEREST, FEES, PENALTIES, PRINCIPAL. |
| `com.smss.loanmath.allocation.DueBucket` | enum | STABLE | smss-loan-math#08 | OVERDUE (due before V), CURRENT (V..currentDueThrough), FUTURE. |
| `com.smss.loanmath.allocation.ComponentAmounts` | record | STABLE | smss-loan-math#08 | Amount per component; `of(component)`, `total()`. |
| `com.smss.loanmath.allocation.InstalmentBalance` | record | STABLE | smss-loan-math#08 | Number, due date, outstanding per component, paid before. |
| `com.smss.loanmath.allocation.AllocationLine` | record | STABLE | smss-loan-math#08 | Step, instalment, amount, in fill order. |
| `com.smss.loanmath.allocation.InstalmentAllocation` | record | STABLE | smss-loan-math#08 | Paid and remaining per component, bucket, status. |
| `com.smss.loanmath.allocation.InstalmentStatus` | enum | STABLE | smss-loan-math#08 | PAID, OVERDUE, PARTIALLY_PAID, DUE (first match wins). |
| `com.smss.loanmath.allocation.AllocationResult` | record | STABLE | smss-loan-math#08 | Lines, instalments, allocated, overpayment; `allocated + overpayment = payment`. |

## Golden vectors

- Format: `golden-vectors.schema.json` (JSON Schema 2020-12). Each vector has `id` (`TV-<AREA>-NN`,
  never reused), `capability`, `source`, `description`, `sinceVersion`, `inputs`, `expected`.
  SCHEDULE, ACCRUAL (0.3.0), DPD (0.4.0), CLASSIFICATION / PROVISIONING / PAR (0.5.0), EAR and PAYOFF (0.7.0), PENALTY and ALLOCATION (0.8.0), LIQUIDITY and CORE_CAPITAL (0.9.0), BACK_DATED_RECALCULATION (0.10.0) vectors have typed input/expected shapes; other capabilities get theirs
  additively with the tickets that add vectors. Readers ignore unknown properties.
- 0.1.0 carries TV-SCH-01 (§15.1) and TV-EAR-01 (§15.6) exactly as stated in the SRS. 0.2.0 adds TV-SCH-02 (equal principal), TV-SCH-03 (actual/365), TV-SCH-04 (financed fee) and TV-SCH-05 (fixed days, rounding unit 1,000), computed outside the library. 0.3.0 adds TV-ACC-01 (30-day month), TV-ACC-02 (31-day month), TV-ACC-03 (February) and TV-ACC-04 (Loss stop), run day by day through `DailyAccrual`. 0.4.0 adds TV-DPD-01 (τ = 0, several instalments overdue), TV-DPD-02 / TV-DPD-03 (the same rounding residue with τ = 1,000 and τ = 0), TV-DPD-04 (as-of before the due date) and TV-DPD-05 (everything past due within τ). 0.5.0 adds TV-CLS-01 (general band edges 5/6, 30/31, 60/61, 90/91), TV-CLS-02 (housing edges 90/91, 180/181, 360/361 with a caller-supplied 0–90 treatment), TV-CLS-03 (housing bands without the 0–90 treatment: `expected.errorCode`), TV-CLS-04 (restructured held class), TV-PRV-01 / TV-PRV-02 (BR-LSV-007 rates, half-shilling rounding) and TV-PAR-01 / TV-PAR-02 (PAR 1/30/60/90 edges, zero total). A CLASSIFICATION vector runs one `classify` call per loan with the shared bands; an `expected.errorCode` means every call must fail with that `LoanMathInputException` code. 0.6.0 runs TV-EAR-01 through `EffectiveAnnualRate` (no new vector). 0.7.0 adds TV-PAY-01 (TV-SCH-01 after instalment 2, D mid-period), TV-PAY-02 (D on the due date: scheduled interest) and TV-PAY-03 (overdue interest, fees and a half-shilling penalty; total rounded). 0.8.0 adds TV-PEN-01 (grace edge and cap over six days, run in order carrying `chargedAfter`), TV-PEN-02 (annual rate on principal and interest, actual/365), TV-PEN-03 (fees in the basis, half-shilling rounding), TV-ALLOC-01 (partial payment in the FR-LSV-020 order), TV-ALLOC-02 (overpayment returned) and TV-ALLOC-03 (a different caller order, steps outside it never filled). 0.9.0 adds TV-LIQ-01 (segregated collateral account not counted), TV-LIQ-02 (half-up ratio), TV-LIQ-03 (zero total assets), TV-CAP-01 (surplus), TV-CAP-02 (current-year loss, shortfall), TV-CAP-03 (higher BoT minimum) and TV-CAP-04 (exactly at the minimum). 0.10.0 adds TV-BDR-01 (payment back-dated across an instalment due date: penalties that would not have arisen reverse, the due-date true-up nets period 1) and TV-BDR-02 (payment back-dated across a month-end, booked in the next accounting period). 0.11.0 adds TV-PAY-04 (matured loan, no accrual after maturity), TV-PAY-05 (matured loan with accrual after maturity), TV-PAY-06 (Loss from a date mid-period) and TV-PAY-07 (written off after maturity); PAYOFF inputs gain optional `accrualStoppedFrom` and `accrueAfterMaturity`; BACK_DATED_RECALCULATION inputs gain the required `accrueAfterMaturity` and `penalty.capScope` (TV-BDR-01/02 state `false` and `LOAN`, their expected values unchanged) and optional `accrualStoppedFrom`.
- `GoldenVectorRunnerTest` runs every vector on every build: an UNIMPLEMENTED capability must throw
  `NotYetImplementedException`; an implemented one must match every stated output to the shilling
  (percent values after half-up rounding to the stated decimals). A vector without an adapter
  fails the build.
- New vectors must be computed independently of the library (SRS worked example or a reviewed
  spreadsheet) and are added in the release that implements the capability.

## Quality gates (D-32 (c), §24.1)

`./gradlew :libs:smss-loan-math:build` runs on every commit: all tests including every golden vector,
the 100 % branch-coverage gate on the whole library (`smssLibrary { requireFullBranchCoverage }`,
JaCoCo), the API baseline check and the contracts lint.
