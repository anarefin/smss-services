# smss-chassis changelog

Semantic versioning (D-16). MAJOR: any breaking change to the public API, that is removing or
changing a line of `contracts/smss-chassis/public-api.txt` or a breaking event schema change, also
while in 0.x (the next breaking release after 0.x is 1.0.0). MINOR: new API or an UNIMPLEMENTED
entry point that becomes implemented. PATCH: fixes only. `ApiCompatibilityTest` fails a breaking
change unless the MAJOR version went up.

Each service pins its own version in `services/<name>/gradle/smss.versions.toml` and upgrades on
its own schedule. Read the upgrade notes of every version between yours and the target.

## [Unreleased] (next MINOR, 0.2.0)

### Added
- smss-chassis#03, §18.1 API conventions:
  - `ProblemAdvice`: base for a service's `@RestControllerAdvice`; every error is RFC 9457
    `application/problem+json` with a stable `code`, title/detail in English or Kiswahili per
    `Accept-Language`, `rule_key`/`rule_version` when a rule blocked the request, and no exception
    messages, stack traces, SQL or schema names.
  - `ProblemMessages`: English/Kiswahili catalogue by code, extensible with service bundles.
  - `ProblemCodes`: IF_MATCH_REQUIRED, INVALID_PAGINATION, VALIDATION_FAILED, UNAUTHENTICATED,
    FORBIDDEN, NOT_FOUND, METHOD_NOT_ALLOWED, NOT_ACCEPTABLE, UNSUPPORTED_MEDIA_TYPE, RATE_LIMITED,
    REQUEST_REJECTED, INTERNAL_ERROR.
  - `ApiProblemException(status, code, args...)`, `ApiProblemException.ruleBlocked(ruleKey, version)`,
    `detailArgs()`; `Problem.toWireMap()`, `Problem.ABOUT_BLANK`.
  - `CursorPageRequest`, `CursorPage`, `Cursors`: cursor pagination, default 50, max 500.
  - `IfMatch`: If-Match check (428 / 412 VERSION_CONFLICT) and `etag(version)`.
  - `SmssJsonModule`: Jackson 3 module for Money as two-decimal strings and ISO-8601 dates/timestamps.
- smss-chassis#07, Money (§17.1, §21.4 as amended by D-28 / D-32):
  - `MoneyConverter`: auto-applied JPA converter, Money <-> NUMERIC(18,2), exact on read.
  - `Money.divide(BigDecimal, RoundingMode)`; `Money.PRECISION` (18).
  - Every Money factory and operation refuses a value beyond NUMERIC(18,2) (more than 16 integer
    digits) with `ArithmeticException`.

### Changed
- smss-chassis#07: `Money.parse` (and so the `SmssJsonModule` money deserializer) accepts only a strict
  plain decimal `-?digits[.d{1,2}]`, at most 20 characters, checked before any `BigDecimal` is built.
  Exponents ("1e9"), "+", whitespace, grouping and non-ASCII digits now throw `NumberFormatException`
  (JSON: invalid-money error) instead of being parsed (blocks BigDecimal exponent amplification).

### Upgrade notes
- Money in entities: create the column as `NUMERIC(18,2)` in Flyway, annotate the attribute
  `@Column(precision = 18, scale = 2)`, and make `MoneyConverter` visible to the persistence unit
  (add `com.smss.chassis.money` to `@EntityScan` or list the class); it applies itself to every Money.
  The chassis takes `jakarta.persistence` from the service's classpath (data-jpa).
- Add `@RestControllerAdvice public class ApiExceptionHandler extends ProblemAdvice {}` and
  `@Bean SmssJsonModule smssJsonModule()` to the service. Remove any own problem+json handler.
- The new types use Spring MVC, spring-tx, jakarta.validation, the servlet API and Jackson 3 from the
  service's classpath (`compileOnly` in the chassis; the POM still declares no dependencies).

## [0.1.0] - 2026-12-05

### Added
- First published artifact `com.smss:smss-chassis:0.1.0` with the full public API surface; list,
  entry points and stability in `contracts/smss-chassis/public-api.md`.
- Implemented: `TenantContext`, `EventEnvelope` (§18.3 wire names), `OutboxMessage`, `Money`
  (no double/float, explicit rounding), `SmssClock` (`system()`, `fixed()`), `Problem` and
  `ProblemCodes`, `ApiProblemException`, data-protection and exception value types, `ChassisInfo`.
- Unimplemented with fixed signatures (every call throws `NotYetImplementedException`):
  `TenantDataSource` (#02), `OutboxPublisher` (#04), `InboxGuard` (#05), `IdempotencyStore` (#06),
  `ServiceTokenProvider` (#08), `AuditWriter` (#09), `ExceptionPublisher` (#10), `UsageMeter` (#12),
  `FieldProtector` (#13), `Masker` (#14).
- Contract registry skeleton `contracts/smss-chassis/` with JSON Schemas for the §18.3 envelope,
  `exception.Raised`, `exception.Resolved` and `platform.UsageReported` (CC-001).

### Upgrade notes
- First version: add `smss-chassis = "0.1.0"` to your `services/<name>/gradle/smss.versions.toml`
  and depend on `smss<Name>.smss.chassis`. No runtime dependencies are pulled in.
- Code against the interfaces now; register `X.unimplemented()` placeholders where you need a bean.
  They throw at call time, so a service never runs believing an unimplemented capability worked.
  Replace them when the delivering ticket's version ships (see the table in public-api.md).
