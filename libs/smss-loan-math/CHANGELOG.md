# smss-loan-math changelog

Semantic versioning (D-17). Compatibility rules:

- **MAJOR**: any breaking change to the public API, that is removing or changing a line of
  `libs/smss-loan-math/contracts/public-api.txt`, also while in 0.x (the next breaking release after
  0.x is 1.0.0); or a change to a golden vector's expected values (a correction gets a new vector
  ID and the old one is retired in a MAJOR).
- **MINOR**: additive releases only: new entry points, new types, new golden vectors, new
  optional bundle fields, new error codes, or an UNIMPLEMENTED capability becoming implemented.
  The request/result records of an UNIMPLEMENTED capability may still change in the MINOR release
  that implements it (no caller can depend on a result that was never returned); from then on
  they are STABLE.
- **PATCH**: fixes only, no signature or vector change.
- `ApiCompatibilityTest` fails a breaking change unless the MAJOR version went up.

The library jar and the golden-vector bundle (`com.smss:smss-loan-math:<version>:golden-vectors@json`)
always carry the same version. Each service pins its own version in `services/<name>/gradle/smss.versions.toml`
and upgrades on its own schedule; read the upgrade notes of every version between yours and the target.

## [0.11.0] - 2026-12-05

Review fixes (payoff accrual stop and post-maturity, recalculation parameters, EAR precision).
Additive API: every 0.10.0 signature stays; the expected values of every existing golden vector are unchanged.

### Added
- `accrual.DatedAccrualStop(reason, effectiveFrom)`: accrual stopped (LOSS / WRITTEN_OFF, FR-LSV-010)
  from a date on, that day and the §15.2 true-up included; `on(day)` gives the stop in force.
- `PayoffRequest.accrualStop` (null: accrual runs): §15.7 interest accrued is zero from the stop date.
- `PayoffRequest.accrueAfterMaturity` (`RuleValue<Boolean>`): Payoff(D) for D after `nextDueDate`
  (an overdue, matured loan; `nextDueDate` is then the maturity date). Interest accrued = the matured
  instalment's interest (true-up) plus, only when the rule value is true, §15.2 accrual from the day
  after maturity to D. Required for such a D (`LOAN_MATH_INVALID_PARAMETER` without it), echoed in
  `parametersUsed()` when given. The 9-value constructor stays (accrual runs, D up to `nextDueDate`).
- `RecalculationRequest.accrueAfterMaturity` (required, no built-in default) replaces the library-fixed
  "no accrual after maturity": when true, accrual continues after the last due date and is owed at once
  as interest of the last instalment. Echoed in `parametersUsed()` after τ and the order.
- `RecalculationRequest.accrualStoppedFrom` (`DatedAccrualStop`, null: none): a loan that turned Loss or
  was written off during the replay stops accruing from that date; `accrualStop` still applies to every day.
- `penalty.PenaltyCapScope` (LOAN, INSTALMENT) and `PenaltyTerms.capScope` (required): the replay passes
  the penalty charged to date within the caller's scope (the loan, or the instalment the penalty
  attaches to) to `LatePenalty`; echoed in `parametersUsed()` after the cap.
- `DaysPastDue.MAX_UNPAID_TOLERANCE` (§15.4 bound on τ, TZS 1,000) and `AnnualRate.DAYS_PER_YEAR`
  (actual/365, now the single divisor of `ScheduleGenerator`, `DailyAccrual` and `LatePenalty`). No
  behaviour change.
- Golden vectors TV-PAY-04 (matured, no accrual after maturity), TV-PAY-05 (matured, accrual after
  maturity), TV-PAY-06 (Loss from a date mid-period), TV-PAY-07 (written off after maturity). Bundle
  schema: PAYOFF inputs gain optional `accrualStoppedFrom` and `accrueAfterMaturity`;
  BACK_DATED_RECALCULATION inputs gain required `accrueAfterMaturity` and `penalty.capScope` (TV-BDR-01/02
  now state `false` / `LOAN`, as the 0.10.0 behaviour) and optional `accrualStoppedFrom`.

### Changed
- `EffectiveAnnualRate`: rates are returned at the rate convention's 6 decimals (half-up), not 12;
  nominal (i × m) and EAR derive from the returned 6-decimal periodic rate. TV-EAR-01 is unchanged
  (i 0.036129, nominal 0.433548, EAR 0.530967). The solver tolerance stays 1E-12.

### Upgrade notes
- Back-dated recalculation: the deprecated 0.10.0 constructors of `RecalculationRequest` and
  `PenaltyTerms` still compile and link but carry no `accrueAfterMaturity` / cap scope, so
  `recalculate` rejects them with `LOAN_MATH_INVALID_PARAMETER`. Pass both from the rule engine /
  product (`false` and `LOAN` reproduce 0.10.0).
- EAR callers that displayed more than 6 decimals now get 6.
- Not changed (review note): EAR is 0 when the cash flows add up exactly to P_net.

## [0.10.0] - 2026-12-05

### Added (smss-loan-math#09, §15.3, FR-LSV-021 calculation, decision G7, TV-BDR-01..02)
- `BackDatedRecalculation.recalculate` is implemented. V on or after the last processed date:
  `recalculated` false and an empty result. Otherwise the loan is replayed day by day from the
  disbursement date to the last processed date, composing the library's own functions: §15.2
  `DailyAccrual` (principal owed at the start of the day, due-date true-up, none after maturity), the
  day's history events (PAYMENT through `RepaymentAllocation`, CURRENT = due from the value date
  through the next due date on or after it; FEE_CHARGED to the instalment next due; PENALTY_CHARGED
  before V), the new payment on V after them, then from V on §15.4 `DaysPastDue` (unpaid = principal
  + interest + fees) and `LatePenalty` (overdue amounts, days late = DPD, loan-level cap; a penalty
  attaches to the oldest instalment with unpaid principal, interest or fees).
- Two replays: recalculated (with the payment, penalties recomputed; none when `penalty` is null)
  and as posted (without it, penalties from V on taken from `posted`). The result is only the
  non-zero differences, each dated today (posting date) with value date V and the caller's accounting
  period: INTEREST_ACCRUED and PENALTY (recomputed − posted over V..last processed date),
  PRINCIPAL_DUE, INTEREST_DUE, FEE_DUE, PENALTY_DUE (owed at the end of the last processed date) and
  OVERPAYMENT (unapplied money). Posted amounts are inputs only and are never restated. The
  recomputed DPD is returned for every day V..last processed date. `parametersUsed()` echoes τ, the
  order and the four penalty values.
- Shape change of the previously UNIMPLEMENTED records (allowed in the implementing MINOR):
  `RecalculationRequest` gains `accountingPeriod`, `annualRate`, `accrualStop` and `penalty`
  (new `PenaltyTerms`), and `allocationOrder` is now `RuleValue<List<AllocationStep>>`;
  `AdjustmentComponent` gains PENALTY_DUE and OVERPAYMENT; `LoanEventType.REVERSAL` is removed
  (pass the history net of reversals). The recalculation types are now STABLE.
- Invalid input: missing payment, dates, amounts, rate, accrual stop or schedule; a non-positive
  payment; posting date before the last processed date; not exactly one DISBURSEMENT or its amount
  differing from the schedule's principal; V or an event outside disbursement..last processed date;
  due dates not strictly increasing after the disbursement; posted days not exactly one per day
  V..last processed date → `LOAN_MATH_INVALID_TERMS`. τ, order and penalty parameters are checked by
  the composed functions → `LOAN_MATH_INVALID_PARAMETER`.
- Golden vectors TV-BDR-01 (across an instalment due date) and TV-BDR-02 (across a month-end); the
  bundle schema gains typed BACK_DATED_RECALCULATION shapes.

### Upgrade notes
- Pin `smss-loan-math = "0.10.0"` in loan-servicing for FR-LSV-021. Pass the open accounting period
  from finance, the penalty terms only where the agreement states a penalty (BR-COL-002), and the
  allocation order from the rule engine. Post each adjustment as a new entry under maker-checker
  (reverse and replace; never edit the posted days) and store `parametersUsed()` and
  `LoanMathInfo.version()` with it.

## [0.9.0] - 2026-12-05

### Added (smss-loan-math#10, §15.8, TV-LIQ-01..03, TV-CAP-01..04)
- `CapitalAndLiquidity.liquidAssetsRatio` is implemented: (cash + bank balances excluding the
  segregated collateral account + eligible T-bills and bonds) ÷ total assets, a decimal fraction
  half-up to 6 decimals. The segregated collateral account is a separate input and is never counted.
  Total assets of zero give 0.000000, never a division error. `parametersUsed()` is empty.
- `CapitalAndLiquidity.coreCapital` is implemented: paid-up share capital + capital grants + reserves
  + retained earnings (incl. current-year profit or loss, which may be negative), compared with the
  minimum core capital the caller takes from the rule engine (BR-FIN-002: TZS 20,000,000 or the
  higher amount BoT set for the MFI; never held by the library). Returns `surplusOrShortfall`
  (negative is a shortfall) and `meetsMinimum`; `parametersUsed()` echoes the minimum. Exact sums,
  no rounding.
- Invalid input: a missing or negative amount (retained earnings may be negative), or liquid assets
  plus the segregated collateral account above total assets → `LOAN_MATH_INVALID_TERMS`; a missing
  or negative minimum → `LOAN_MATH_INVALID_PARAMETER`.
- The capital types are now STABLE (no shape change). Golden vectors TV-LIQ-01..03 and
  TV-CAP-01..04; the bundle schema gains typed LIQUIDITY and CORE_CAPITAL shapes.

### Upgrade notes
- Pin `smss-loan-math = "0.9.0"` in finance and compliance-reporting. Pass the minimum core capital
  as a `RuleValue` from `POST /evaluate` and record its rule key and version and
  `LoanMathInfo.version()` with the result.

## [0.8.0] - 2026-12-05

### Added (smss-loan-math#08, §15.3 supporting, BR-LSV-002 / FR-LSV-011 / FR-LSV-020 calculation, decision G7)
- `LatePenalty.charge` (new, STABLE): penalty for one loan-day. Zero while days late ≤ grace days;
  after grace, basis × rate (`PER_DAY`) or basis × rate ÷ 365 (`PER_ANNUM_ACTUAL_365`), half-up
  once to whole shillings, never taking the penalty charged to date above the cap. Basis is overdue
  principal, principal + interest, or principal + interest + fees; penalties are never a basis and
  the penalty is its own component, never added to fees. Grace days, basis, rate and cap are
  `RuleValue`s, all echoed in `parametersUsed()`.
- `RepaymentAllocation.allocate` (new, STABLE): fills the caller's `AllocationStep` order strictly,
  oldest instalment first (due date, then number). Buckets on the value date V: due before V is
  OVERDUE, V through `currentDueThrough` is CURRENT, later is FUTURE (principal only, future
  interest is never collected). A step not in the order is never filled; the remainder is returned
  as `overpayment` and never applied. Result: fills in order, paid and remaining per component per
  instalment, status PAID / OVERDUE / PARTIALLY_PAID / DUE. The order is a `RuleValue`; the library
  holds no default. FR-LSV-020's "fees and penalties" is two steps (`*_FEES`, `*_PENALTIES`).
- Golden vectors TV-PEN-01..03 and TV-ALLOC-01..03; the bundle schema gains typed PENALTY and
  ALLOCATION shapes.
- `BackDatedRecalculation` (#09, still UNIMPLEMENTED) will reuse these functions; its
  `RecalculationRequest.allocationOrder` (`RuleValue<List<String>>`) may become
  `RuleValue<List<AllocationStep>>` in the release that implements it.

### Upgrade notes
- Pin `smss-loan-math = "0.8.0"`. loan-servicing: take grace days, basis, rate and cap from the
  product version / rule engine (only for agreements that state a penalty, BR-COL-002; skip loans
  with the deceased flag), call once per loan-day at end of day and carry `chargedAfter`; take the
  allocation order (FR-LSV-020: OVERDUE_INTEREST, OVERDUE_FEES, OVERDUE_PENALTIES, OVERDUE_PRINCIPAL,
  then the CURRENT_ steps, then FUTURE_PRINCIPAL) from the rule engine, set `currentDueThrough` per
  your servicing policy, hand FUTURE_PRINCIPAL amounts to the prepayment path (FR-LSV-024) and
  `overpayment` to the customer-liability path (FR-LSV-023). Store `parametersUsed()` and
  `LoanMathInfo.version()` with each charge and allocation.
- Map `LOAN_MATH_INVALID_PARAMETER` (missing or invalid grace, basis, rate, cap or order) and
  `LOAN_MATH_INVALID_TERMS` (missing dates, negative amounts, non-positive payment, repeated
  instalment number, `currentDueThrough` before the value date) to your own problem+json codes.

## [0.7.0] - 2026-12-05

### Added (smss-loan-math#06, §15.7, TV-PAY-01..03)
- `PayoffQuote.quote` is implemented: Payoff(D) = principal outstanding + interest accrued to D +
  fees and penalties due. Interest accrued to D = interest already fallen due and unpaid
  (`interestOverdue`) + the §15.2 accrual of the current period: `DailyAccrual` run day by day on
  the principal outstanding from the day after `interestAccruedFrom` up to and including D, posted
  to whole shillings. On the instalment's due date the §15.2 true-up applies, so the interest equals
  `nextScheduledInterest`.
- No interest after D and no early-settlement fee (BR-LSV-003; LC-02): `Payoff` has no such
  component. Each component is returned separately; `total` is their sum rounded half-up to whole
  shillings. `parametersUsed()` is empty (no rule value is involved).
- Shape change of the previously UNIMPLEMENTED records (allowed in the implementing MINOR):
  `PayoffRequest` gains `interestOverdue` (after `nextScheduledInterest`) and `Payoff` gains
  `interestOverdue` (after `principal`), so arrears interest is itemised instead of lost. The payoff
  types are now STABLE.
- Invalid input is `LOAN_MATH_INVALID_TERMS`: a missing value, a negative amount, D outside
  [interestAccruedFrom, nextDueDate], or a next due date not after interestAccruedFrom.
- Golden vectors TV-PAY-01 (mid-period), TV-PAY-02 (D on the due date) and TV-PAY-03 (arrears,
  fees and a half-shilling penalty); the bundle schema gains typed PAYOFF shapes.

### Upgrade notes
- Pin `smss-loan-math = "0.7.0"` for early settlement and payoff letters (FR-LSV-025). Pass the
  last due date (or disbursement date) as `interestAccruedFrom` and the current instalment's due
  date and scheduled interest; quotes past the next due date need the loan's arrears expressed as
  `interestOverdue` with the period moved forward.
- Loans with accrual stopped (Loss, written off; FR-LSV-010) are not handled here: the library
  always accrues the current period. Callers quote such loans from their posted balances.
- Record `LoanMathInfo.version()` with the quote.

## [0.6.0] - 2026-12-05

### Added (smss-loan-math#07, §15.6, TV-EAR-01)
- `EffectiveAnnualRate.compute` is implemented: solves P_net = Σ CF_k ÷ (1 + i)^t_k for the
  periodic internal rate i; EAR = (1 + i)^m − 1; nominal annual equivalent = i × m. The periodic
  rate is returned half-up to 12 decimals; nominal and EAR are derived from that returned rate so
  the three disclosed figures agree.
- Solver: exact decimal arithmetic (`MathContext.DECIMAL128`, no binary floating point), bracket
  from [0, 1] with a doubling upper bound, then bisection to `EffectiveAnnualRate.TOLERANCE`
  (1E-12 per period); bracketing plus bisection capped at `EffectiveAnnualRate.MAX_ITERATIONS`
  (200). Deterministic: same inputs, same result and iteration count.
- Method selection (OI-16): `EarRequest.method()` is a rule-engine `RuleValue<String>`;
  `EffectiveAnnualRate.SRS_15_6_IRR` (`"SRS-15.6-IRR"`) is the SRS formula. A BoT-prescribed formula
  arrives as a new identifier in a later MINOR; callers keep passing the rule value. An unknown or
  missing method is rejected with `LOAN_MATH_INVALID_PARAMETER`. `parametersUsed()` echoes it.
- `EarRequest.forLoan(principal, chargesDeductedAtPayout, cashFlows, m, method)`: P_net = principal
  minus every mandatory fee and premium deducted at payout. Fees and premiums paid with instalments
  are cash flows of their period; several cash flows may share a period and add up.
- `LoanMathInputException.NO_SOLUTION` (`LOAN_MATH_NO_SOLUTION`): cash flows add up to less than
  P_net (no non-negative rate) or the iteration cap is reached. Cash flows exactly equal to P_net
  give i = 0.
- TV-EAR-01 now runs through the entry point and matches (i = 3.6129 %, nominal 43.35 %,
  EAR 53.10 %). The EAR types (`EffectiveAnnualRate`, `EarRequest`, `CashFlow`, `EarResult`) are
  now STABLE; their existing shapes did not change.

### Upgrade notes
- Pin `smss-loan-math = "0.6.0"` for the KFS and agreement EAR (reg. 39(2)(d)). Take the method
  from the rule engine (`POST /evaluate`) and store `parametersUsed()` and `LoanMathInfo.version()`
  with the disclosure.
- Include every mandatory fee and premium: deducted at payout via `forLoan` (or subtract them from
  `netAmountReceived` yourself), paid with instalments as extra `CashFlow`s in their period.
- Map `LOAN_MATH_NO_SOLUTION`, `LOAN_MATH_INVALID_TERMS` (non-positive P_net, m < 1, no cash flows,
  cash flow with period < 1 or missing/negative amount) and `LOAN_MATH_INVALID_PARAMETER` to your
  own problem+json codes.

## [0.5.0] - 2026-12-05

### Added (smss-loan-math#05, §15.5)
- `PortfolioQuality.classify`: class from DPD using the caller's bands (`RuleValue<List<ClassBand>>`,
  BR-LSV-006 general / BR-LSV-008 housing, from the rule engine). The bands must cover every DPD
  from 0 exactly once and end in one open band; a gap, an overlap (for example the reg. 45(3)–(4)
  day-180 overlap, LC-01) or a missing open band is rejected with `LOAN_MATH_INVALID_PARAMETER`.
  Housing DPD 0–90 is open item OI-03: the library assumes no class, so housing bands without a
  caller-supplied 0–90 treatment are rejected whatever the loan's DPD.
- Restructured loans (FR-LSV-042): with `restructuredHeldClass` set, the class does not improve
  below the held class (`heldForRestructure` true); a worse DPD class still applies. The caller ends
  the hold (3 on-time instalments [Default], OI-08) by passing null.
- Month-end freeze stays with loan-servicing (FR-LSV-032): the library classifies for the as-of date
  it is given.
- `PortfolioQuality.provision`: per loan, outstanding principal × class rate (`RuleValue<Map<LoanClass,
  BigDecimal>>`, BR-LSV-007), half-up to whole shillings; MFI total = sum of the per-loan amounts.
  Every class provisioned needs a rate from 0 to 1 with at most 6 decimals.
- `PortfolioQuality.portfolioAtRisk`: PAR(x) = outstanding principal of loans with DPD > x ÷ total
  outstanding principal for each requested x (1, 30, 60, 90), a fraction half-up to 6 decimals; a zero
  total gives 0 for every ratio.
- Not provided: write-off ratio, portfolio yield, operating expense ratio and repayment rate (§15.5
  points to the report catalogue, which gives no formula); they arrive when the definitions do.
- The portfolio types are now STABLE (shapes unchanged). Golden vectors TV-CLS-01..04, TV-PRV-01..02
  and TV-PAR-01..02; the bundle schema gains typed CLASSIFICATION / PROVISIONING / PAR shapes and an
  `expected.errorCode` form for CLASSIFICATION.

### Upgrade notes
- Pin `smss-loan-math = "0.5.0"`. loan-servicing: take the bands per loan type from the rule engine
  (housing must include the OI-03 0–90 treatment), classify at month-end for the frozen class and
  store `parametersUsed()` with `LoanMathInfo.version()`. finance: pass the frozen classes and the
  BR-LSV-007 rates. compliance-reporting: pass thresholds 1, 30, 60, 90.
- Map `LOAN_MATH_INVALID_PARAMETER` (bands or rates missing or invalid, thresholds empty or negative)
  and `LOAN_MATH_INVALID_TERMS` (missing as-of date, negative DPD, missing class, missing or negative
  principal) to your own problem+json codes.

## [0.4.0] - 2026-12-05

### Added (smss-loan-math#04, §15.4)
- `DaysPastDue.compute` is implemented: DPD = max(0, as-of date − due date of the oldest instalment
  with unpaid amount > τ). "Oldest" is the earliest due date (ties: lowest instalment number); the
  instalment list may be in any order. An instalment with unpaid residue ≤ τ is ignored and the next
  oldest unpaid instalment drives DPD. `oldestUnpaidInstalment` is null when DPD is 0.
- End-of-day semantics: the caller passes each instalment's unpaid amount after all same-day
  receipts. Group-loan rule BR-LSV-004 is not applied inside the library; loan-servicing applies it
  on top.
- τ (unpaid tolerance) is a required `RuleValue<Amount>` ([Default] TZS 0); a value below 0 or above
  TZS 1,000 (§15.4) is rejected with `LOAN_MATH_INVALID_PARAMETER`. `parametersUsed()` echoes τ.
- The DPD types (`DaysPastDue`, `DpdRequest`, `DpdResult`, `InstalmentDue`) are now STABLE; their
  shapes did not change.
- Golden vectors TV-DPD-01 to TV-DPD-05 on TV-SCH-01 due dates (τ = 0 with several overdue
  instalments, τ = 1,000 vs τ = 0 with a rounding residue, as-of before the due date, all within τ);
  the bundle schema gains typed DPD inputs/expected shapes.

### Upgrade notes
- Pin `smss-loan-math = "0.4.0"` for DPD. Call after the day's receipts are applied, take τ from the
  rule engine (`POST /evaluate`) and store `parametersUsed()` and `LoanMathInfo.version()` with the
  result. Group loans: apply BR-LSV-004 to the per-loan results yourself.
- Map `LOAN_MATH_INVALID_PARAMETER` (τ missing or outside 0..1,000) and `LOAN_MATH_INVALID_TERMS`
  (missing as-of/due date/unpaid, negative unpaid) to your own problem+json codes.

## [0.3.0] - 2026-12-05

### Added (smss-loan-math#03, §15.2)
- `DailyAccrual.accrue` is implemented: daily accrual = outstanding principal × R ÷ 365, half-up to
  6 decimals, accrued per loan at 6 decimals. The posted amount is
  the accrued total rounded half-up to whole shillings minus what was already posted, so the
  sub-shilling residue is carried forward, never lost. On the due date (`scheduledInterestDue`
  given) the true-up = scheduled interest − posted so far (may be negative), so posted interest at
  the due date equals the instalment's scheduled interest exactly.
- Accrual stop (FR-LSV-010): with `AccrualStop.LOSS` or `WRITTEN_OFF` the day's accrual, posted
  amount and true-up are zero, totals are carried unchanged and `stoppedBecause` states why.
- The accrual types (`DailyAccrual`, `AccrualRequest`, `AccrualResult`, `AccrualStop`) are now
  STABLE; their shapes did not change.
- Golden vectors TV-ACC-01 (30-day month), TV-ACC-02 (31-day month), TV-ACC-03 (February) and
  TV-ACC-04 (Loss stop), all on TV-SCH-01 instalments, computed outside the library; the bundle
  schema gains typed ACCRUAL inputs/expected shapes.

### Upgrade notes
- Pin `smss-loan-math = "0.3.0"` for accrual. Call once per loan-day, the due date included; start
  each instalment with `accruedBefore` 0 and `postedBefore` 0 and carry `accruedAfter` /
  `postedAfter` into the next day. Pass `scheduledInterestDue` only on the instalment's due date.
- Store accrued interest as NUMERIC(…,6); post `postedAmount` and `trueUp` (whole shillings).
- `parametersUsed()` is empty: accrual takes no rule-engine value. Map `LOAN_MATH_INVALID_TERMS`
  (missing date/rate/stop/posted total, negative principal) and `LOAN_MATH_INVALID_AMOUNT`
  (accrued-before negative, oversized or beyond 6 decimals) to your own problem+json codes.

## [0.2.0] - 2026-12-05

### Added (smss-loan-math#02, §15.1, TV-SCH-01)
- `ScheduleGenerator.generate` is implemented: reducing-balance schedules, annuity
  (A = P·r ÷ (1 − (1 + r)^−n), rounded once to the caller's rounding unit) and equal principal
  (P ÷ n rounded to the rounding unit), periodic rate R ÷ 12 (MONTHLY) or R × d ÷ 365
  (FIXED_DAYS, and the ACTUAL_365 annuity amount), actual/365 interest from the due dates, financed
  fee per instalment as a separate component, last instalment closes the balance at exactly zero.
  No flat-rate method (BR-MEM-002). `parametersUsed()` echoes the rounding-unit `RuleValue`.
- The schedule types (`ScheduleGenerator`, `ScheduleRequest`, `Schedule`, `ScheduleLine`,
  `ScheduleMethod`, `PeriodBasis`) are now STABLE; their shapes did not change.
- Golden vectors TV-SCH-02 (equal principal), TV-SCH-03 (actual/365), TV-SCH-04 (financed fee) and
  TV-SCH-05 (fixed 14-day periods, rounding unit TZS 1,000), computed outside the library.
- `LoanMathInputException.INVALID_TERMS` for unusable loan terms (non-positive principal, n < 1,
  negative fee, missing period length, missing/out-of-order/wrong number of due dates).
- `Amount.postedFrom(BigDecimal, Amount)`: half-up once, straight to a rounding unit.

### Fixed
- `Amount` and `AnnualRate` reject oversized input (more integer digits than NUMERIC allows, or
  scale above 2 × precision) before any rescaling, so input such as `1E999999999` is never
  expanded; error messages show rejected input in scientific form, truncated to 40 characters.

### Upgrade notes
- Pin `smss-loan-math = "0.2.0"` to generate schedules. Pass the rounding unit from the rule
  engine (`POST /evaluate`) as a `RuleValue` and store `parametersUsed()` and
  `LoanMathInfo.version()` with the schedule.
- `Schedule.instalmentAmount()` excludes the financed fee; each line's `instalment()` includes it.
- For ACTUAL_365 pass `disbursementDate`, one due date per instalment and, for an annuity, the
  product period length in `periodDays`. FIXED_DAYS needs `periodDays` ≥ 1.
- Map `LOAN_MATH_INVALID_TERMS` to your own problem+json code.

## [0.1.0] - 2026-12-05

### Added (smss-loan-math#01, §15 preamble, D-17)
- First published artifact `com.smss:smss-loan-math:0.1.0` (pure Java, no runtime dependencies).
- One entry point per §15 capability, all UNIMPLEMENTED (each call throws
  `NotYetImplementedException` naming the delivering ticket): `ScheduleGenerator` (15.1, #02),
  `DailyAccrual` (15.2, #03), `BackDatedRecalculation` (15.3, #09), `DaysPastDue` (15.4, #04),
  `PortfolioQuality` (15.5, #05), `EffectiveAnnualRate` (15.6, #07), `PayoffQuote` (15.7, #06),
  `CapitalAndLiquidity` (15.8, #10), with their request/result records in domain terms.
- Conventions (STABLE): `Amount` (exact NUMERIC(18,2), posting half-up to whole shillings,
  half-up to a caller-supplied rounding unit), `AnnualRate` (NUMERIC(9,6) annual decimal),
  `RuleValue` (rule-engine value with key and version; every result echoes them in
  `parametersUsed()`), `LoanMathInputException` with stable codes, `LoanMathInfo.version()`.
- Golden-vector bundle `golden-vectors.json` and JSON Schema `golden-vectors.schema.json`, inside
  the jar (`META-INF/smss-loan-math/`) and as separate downloadable files
  `com.smss:smss-loan-math:0.1.0:golden-vectors@json` and `:golden-vectors-schema@json` for the
  DFA Kotlin port. Carries TV-SCH-01 (§15.1) and TV-EAR-01 (§15.6).
- Build gates: 100 % branch coverage on the library, every golden vector run on every build,
  API baseline, no binary floating point, no numeric constants that could hide rule values.

### Upgrade notes
- First release. Add `smss-loan-math = "0.1.0"` to your service catalog and declare
  `implementation("com.smss:smss-loan-math:${version}")`; never `project(...)`.
- Calling any calculation entry point in 0.1.0 throws `NotYetImplementedException`; code against
  the signatures now and upgrade to the MINOR release that implements the capability you need.
- Take every rounding unit, tolerance, band, rate and minimum from the rule engine and pass it as a
  `RuleValue`; store `parametersUsed()` and `LoanMathInfo.version()` with each decision.
