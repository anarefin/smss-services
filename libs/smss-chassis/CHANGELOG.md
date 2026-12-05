# smss-chassis changelog

Semantic versioning (D-16). MAJOR: any breaking change to the public API, that is removing or
changing a line of `contracts/smss-chassis/public-api.txt` or a breaking event schema change, also
while in 0.x (the next breaking release after 0.x is 1.0.0). MINOR: new API or an UNIMPLEMENTED
entry point that becomes implemented. PATCH: fixes only. `ApiCompatibilityTest` fails a breaking
change unless the MAJOR version went up.

Each service pins its own version in `services/<name>/gradle/smss.versions.toml` and upgrades on
its own schedule. Read the upgrade notes of every version between yours and the target.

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
