# smss-loan-math changelog

Semantic versioning (D-17). Compatibility rules:

- **MAJOR**: any breaking change to the public API, that is removing or changing a line of
  `contracts/smss-loan-math/public-api.txt`, also while in 0.x (the next breaking release after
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
