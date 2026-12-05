# smss-chassis changelog

Semantic versioning (D-16). MAJOR: any breaking change to the public API, that is removing or
changing a line of `contracts/smss-chassis/public-api.txt` or a breaking event schema change, also
while in 0.x (the next breaking release after 0.x is 1.0.0). MINOR: new API or an UNIMPLEMENTED
entry point that becomes implemented. PATCH: fixes only. `ApiCompatibilityTest` fails a breaking
change unless the MAJOR version went up.

Each service pins its own version in `services/<name>/gradle/smss.versions.toml` and upgrades on
its own schedule. Read the upgrade notes of every version between yours and the target.

## [0.2.0] - 2026-12-05

### Added (smss-chassis#02, FR-PLT-010 to 012)
- `TenantDataSource` is implemented (was UNIMPLEMENTED, now STABLE): `wrap(DataSource)` sets
  `app.mfi_id` from `TenantContext` on every connection before the first statement and clears it
  when the connection goes back to the pool (a connection that cannot be cleared is aborted, never
  returned). New overload `wrap(shared, directory, dedicatedDatabases)` serves tenancy levels 1, 2
  (MFI's own schema as `search_path`) and 3 (MFI's own database) with the same service code.
- `TenantDataSource.rlsMigrationSql(schema, table)` returns repeatable Flyway SQL: `mfi_id uuid NOT
  NULL`, RLS enabled and forced, policy `tenant_isolation` on `TENANT_PREDICATE`
  (`mfi_id = nullif(current_setting('app.mfi_id', true), '')::uuid`, so no tenant means zero rows,
  never a cast error). `globalTableMigrationSql(schema, table, writerRole)` for platform-wide tables.
- `TenantResolver`: tenant from the token's `CallerIdentity` only; `requireMatchesToken` rejects a
  different mfi_id in path or body (403 `TENANT_MISMATCH`); unknown tenant 403 `TENANT_UNKNOWN`.
- `TenantDirectory` (pluggable lookup), `CachingTenantDirectory` (60 s [Default] TTL, configurable,
  `invalidate`), `TenantPlacement`, `TenancyLevel`.
- `GlobalTableRegistry` (decision proposal G1): platform-wide tables, declared in
  `META-INF/smss/global-tables` (one `schema.table` per line).
- Test-fixtures variant with `com.smss.chassis.testing.RlsTestHarness`: one shared
  `postgres:18-alpine` Testcontainer, Compose-like service roles (no BYPASSRLS), and
  `assertTenantScoped`, `assertSchemaCompliant` (fails any table neither tenant-scoped nor a valid
  registered global table), `assertIsolated` (rows of two MFIs, zero rows without tenant, no cross
  write) and `assertNoBypassRls`.

### Upgrade notes
- Replace your `DataSource` bean with `TenantDataSource.wrap(pool)` (or the directory overload once
  your service binds a `TenantDirectory` to institution-iam); JPA and JdbcTemplate both use it.
- Make every MFI table tenant-scoped in Flyway with `rlsMigrationSql`, list platform-wide tables in
  `META-INF/smss/global-tables`, and add a test that runs `RlsTestHarness.assertSchemaCompliant`
  after your migrations plus `assertIsolated` per table.
- Policies created with the 0.1.0 SRS wording `current_setting('app.mfi_id')::uuid` fail with a cast
  error when no tenant is set; recreate them with `rlsMigrationSql`.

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
