# smss-chassis public API (0.2.0; Unreleased additions in CHANGELOG.md)

smss-chassis has no HTTP API. Its contract is (1) the public Java API of the artifact
`com.smss:smss-chassis` and (2) the event JSON Schemas in `events/`. Services consume it by
coordinates and a pinned version from their own catalog (`services/<name>/gradle/smss.versions.toml`,
template `gradle/templates/service.versions.toml`), never as `project(":libs:smss-chassis")` (D-16).

- Signature baseline: `public-api.txt` (generated, checked by `ApiCompatibilityTest`).
- Changes and upgrade notes: `libs/smss-chassis/CHANGELOG.md`.
- Coordinates: D-16 names the chassis `com.smss.chassis:*`; the repository resolves group `com.smss`
  only (root `settings.gradle.kts`, owned by platform-compose), so 0.1.0 ships as one artifact,
  `com.smss:smss-chassis`. Splitting it into several artifacts later is a MAJOR change.
- No runtime dependencies (JDK only). Since 0.2.0 the artifact also has a `test-fixtures` feature
  variant with the RLS test harness `com.smss.chassis.testing.RlsTestHarness` (Testcontainers
  PostgreSQL) and, since smss-chassis#04, `com.smss.chassis.testing.OutboxTestSupport` (outbox rows as
  wire envelopes, validated against a producer's published JSON Schema from `classpath:contracts/`): `testImplementation(testFixtures("com.smss:smss-chassis:<version>"))`. Test-only, not
  covered by `public-api.txt`. Spring wiring (filters, `@RestControllerAdvice` base,
  JPA entities, auto-configuration) arrives additively with the tickets named below.
- The web support from smss-chassis#03 (`ProblemAdvice`, `SmssJsonModule`) compiles against Spring
  MVC, spring-tx, jakarta.validation, the servlet API and Jackson 3 as `compileOnly` (the outbox from
  smss-chassis#04 adds spring-jdbc; the inbox from smss-chassis#05 uses the same): the POM still has
  no dependencies, and every consumer (a `smss.spring-service` Boot service) already has them.
- Service-to-service auth and correlation (smss-chassis#08) compile against Spring Security 7
  (config, web, oauth2-resource-server, oauth2-jose) and SLF4J as `compileOnly`: a service adds
  `spring-boot-starter-oauth2-resource-server` (change request to platform-compose to put it in
  `smss.spring-service`).

## Stability levels

| Level | Meaning |
|---|---|
| STABLE | Implemented. Signatures change only in a new MAJOR version. |
| INCUBATING | Implemented. Members may be added; existing signatures change only in a new MAJOR version. |
| UNIMPLEMENTED | Signatures fixed so services compile and wire against them now. Every call throws `NotYetImplementedException` naming the delivering ticket and the chassis version: nothing ever silently does nothing. Use `X.unimplemented()` as the placeholder bean until the ticket ships. |

Breaking change (removing or changing any line of `public-api.txt`) needs a new MAJOR version, also
while in 0.x (0.x to 1.0.0). Additions are MINOR. Fixes are PATCH.

## Capabilities and entry points

| Capability | Entry point | Stability | Delivering ticket | Notes |
|---|---|---|---|---|
| tenant context | `com.smss.chassis.tenant.TenantContext` | STABLE | smss-chassis#01 | Thread tenant: `current()`, `require()`, `runAs`, `callAs`. Filled from the token (#08) or envelope (#05). |
| tenant context | `com.smss.chassis.tenant.MissingTenantException` | STABLE | smss-chassis#01 | Thrown by `require()` without a tenant. |
| tenant context | `com.smss.chassis.tenant.TenantDataSource` | STABLE | smss-chassis#02 | `wrap(DataSource)` (level 1) and `wrap(shared, directory, dedicatedDatabases)` (levels 1-3) set `app.mfi_id` (and the level-2 schema) on every JPA/JdbcTemplate connection before the first statement and clear it on return to the pool; `rlsMigrationSql(schema, table)` (mfi_id NOT NULL + `tenant_isolation` policy + FORCE RLS) and `globalTableMigrationSql(schema, table, writerRole)` for Flyway. FR-PLT-010-012. |
| tenant context | `com.smss.chassis.tenant.TenantResolver` | INCUBATING | smss-chassis#02 | Tenant from the token's `CallerIdentity` only: `callAs`/`runAs`/`resolve`; `requireMatchesToken(mfiId)` rejects a different path/body mfi_id with 403 `TENANT_MISMATCH`; unknown tenant 403 `TENANT_UNKNOWN`. |
| tenant context | `com.smss.chassis.tenant.TenantDirectory` | INCUBATING | smss-chassis#02 | Pluggable placement lookup, to be bound to the institution-iam tenant directory contract; `cached(...)` (60 s [Default], configurable), `pooled()`. `placements()` (0.3.0, default empty) lists the level-2/3 placements the cross-tenant jobs must also visit; a directory bound to institution-iam must override it (CHANGE-REQUESTS #12). |
| tenant context | `com.smss.chassis.tenant.MaintenanceRole` | INCUBATING | smss-chassis#02 | Review fix (0.3.0): the only way the cross-tenant jobs reach other MFIs' rows. `provisioningSql(serviceRole)`, run as a superuser once per database (shared and every level-3 database) before the service's Flyway, creates role and schema `<serviceRole>_maintenance` (NOLOGIN, no member role, no BYPASSRLS) holding SECURITY DEFINER functions `outbox_purge`, `idempotency_purge`, `inbox_expired_gaps` that only the service role may execute; they refuse a tenant session, take the cutoff as an argument and return only a count or (mfi_id, consumer, event_id). The table migrations grant that role access with policies `TO` it only. No RLS policy reads any session setting other than `app.mfi_id`. `roleName(serviceRole)`. **Bounded (0.3.0 security fix):** the functions bound their own work, whatever the caller passes. `outbox_purge` raises for any cutoff later than the database's `now()` minus the minimum outbox retention fixed at provisioning (`DEFAULT_MIN_OUTBOX_RETENTION` 48 hours [Default]; `provisioningSql(serviceRole, minOutboxRetention, gapTimeoutFloor, targetSchemas...)` refuses less than `RELAY_RETRY_WINDOW`, 24 hours, NFR-ARC-002), so `'infinity'` can no longer delete undelivered rows; `idempotency_purge` deletes only keys with `expires_at <= least(cutoff, now())`; `inbox_expired_gaps` returns only events held before `least(cutoff, now() - gapTimeoutFloor)` (`DEFAULT_GAP_TIMEOUT_FLOOR` 1 minute [Default]; keep it at or below the shortest gap timeout), at most `MAX_ROWS_CEILING` per call. `max_rows` must be 1..`MAX_ROWS_CEILING` (10000); the retention jobs refuse a larger batch size. `target_schema` must be listed in the allowlist table `<serviceRole>_maintenance.target_schemas` (`TARGET_SCHEMAS`), owned by the maintenance role and not writable by the service role; any other schema raises `not a maintenance target`. The table migrations (`OutboxTables`/`IdempotencyTables`/`InboxTables.migrationSql`) list their schema through `register_target_schema` (`REGISTER_TARGET_SCHEMA`), which accepts only a schema owned by the service role; `provisioningSql` may list schemas too. The bounds use the database clock, not the simulated clock: with simulated time ahead of real time (SIM-007, non-production), `OutboxRetentionJob` fails until real time catches up, and expired keys and gaps are reclaimed or escalated once real time passes them. Re-run `provisioningSql` (any version) to change the bounds; listed schemas stay listed. |
| tenant context | `com.smss.chassis.tenant.CachingTenantDirectory` | INCUBATING | smss-chassis#02 | TTL cache with `invalidate(mfiId)` / `invalidateAll()` on directory change; `placements()` reads through to the source. |
| tenant context | `com.smss.chassis.tenant.TenantPlacement` | INCUBATING | smss-chassis#02 | Level, own database (level 3), own schema (level 2). |
| tenant context | `com.smss.chassis.tenant.TenancyLevel` | STABLE | smss-chassis#02 | Levels 1-3 of SHARED-CORE §5.2. |
| tenant context | `com.smss.chassis.tenant.GlobalTableRegistry` | INCUBATING | smss-chassis#02 | Platform-wide tables (decision proposal G1), declared in `META-INF/smss/global-tables` or `of(...)`. |
| outbox | `com.smss.chassis.outbox.OutboxPublisher` | STABLE | smss-chassis#04 | `jdbc(dataSource, source, clock, json, correlationId)`; `publish(OutboxMessage)` in the caller's `@Transactional` method (D-30), refused outside a transaction on that `DataSource`. Stores the full §18.3 envelope: `event_id` UUID v7, `mfi_id` from `TenantContext`, `aggregate_seq` 1, 2, 3... per (mfi_id, aggregate_id) with no gaps, `occurred_at` from `SmssClock` (microseconds). |
| outbox | `com.smss.chassis.outbox.OutboxMessage` | STABLE | smss-chassis#01 | Input to the publisher; §17.1 outbox columns. Use the constructor without `aggregateSeq` (0.3.0): the publisher assigns it and refuses a non-zero value. |
| outbox | `com.smss.chassis.outbox.OutboxTables` | INCUBATING | smss-chassis#04 | `migrationSql(schema)` for Flyway: `outbox` (§17.1 columns + every §18.3 field under its wire name; `id` is `event_id`) and `outbox_aggregate_seq`, both tenant-scoped with forced RLS; SELECT/DELETE policies `TO` the service's `MaintenanceRole` only (needs `MaintenanceRole.provisioningSql` first; the migration fails otherwise). |
| outbox | `com.smss.chassis.outbox.OutboxRetentionJob` | INCUBATING | smss-chassis#04 | Decision proposal G6: deletes the service's own outbox rows older than the retention (7 days [Default]) in batches (1000 [Default]); `@Scheduled` on `smss.outbox.retention.cron` (default hourly); runs without tenant, in every placement of its `DataSource` (shared schema, each level-2 schema and level-3 database the `TenantDirectory` lists), through `MaintenanceRole` function `outbox_purge`. Age-based only (see Outbox table): configure the retention longer than the relay's delivery and retry window. |
| inbox | `com.smss.chassis.inbox.InboxGuard` | STABLE | smss-chassis#05 | `jdbc(dataSource, transactionManager, clock)`; `handleOnce(consumer, envelope, handler)` starts and commits its own transaction with the tenant from the envelope's mfi_id: inbox row (consumer, event_id, processed_at) first, then the handler; a redelivered event_id returns `false` without running it; a handler exception rolls the inbox row back. Refused inside an active transaction. |
| inbox | `com.smss.chassis.inbox.EventsEndpoint` | INCUBATING | smss-chassis#05 | Body of the consumer's `POST /events` controller: `receive(caller, body, handler)` accepts only the `cdc-relay` service account (401 UNAUTHENTICATED / 403 FORBIDDEN), validates the §18.3 envelope (400 VALIDATION_FAILED), ignores unknown envelope and payload fields, answers 204 after the commit (also for a redelivery); handler failure gives non-2xx so the relay retries. |
| inbox | `com.smss.chassis.inbox.InboxTables` | INCUBATING | smss-chassis#05 | `migrationSql(schema)` for Flyway: `inbox (mfi_id, consumer, event_id, processed_at)`, PK `(mfi_id, consumer, event_id)`, tenant-scoped with forced RLS. Since smss-chassis#10 also `orderingMigrationSql(schema)`: `inbox_aggregate_seq` and `inbox_parked` for `OrderedInbox`, tenant-scoped; `inbox_parked` has a SELECT policy `TO` the service's `MaintenanceRole` only. |
| inbox | `com.smss.chassis.inbox.OrderedInbox` | INCUBATING | smss-chassis#10 | §18.3 ordering (OI-17): `jdbc(dataSource, transactionManager, clock, exceptions, policy)`; `handleInOrder(consumer, envelope, handler)` processes each aggregate in aggregate_seq order (first event must be 1), holds an event ahead of a gap (`PARKED`, still 2xx) without blocking other aggregates, and drains the held events when the gap fills; `escalateExpiredGaps()` raises `EVENT_SEQUENCE_GAP` once per held event older than the gap timeout. A new event with an already processed aggregate_seq is `STALE` (`EVENT_SEQUENCE_STALE` exception). `EventsEndpoint(OrderedInbox, consumer)` uses it. |
| inbox | `com.smss.chassis.inbox.GapPolicy` | INCUBATING | smss-chassis#10 | Gap timeout (5 minutes [Default], OI-17) and the severity, owner role and SLA of the gap exceptions, all configuration. |
| inbox | `com.smss.chassis.inbox.InboxGapEscalationJob` | INCUBATING | smss-chassis#10 | `@Scheduled` on `smss.inbox.gap.cron` (default every minute) calling `escalateExpiredGaps()`; runs without tenant in every placement, finding held events through `MaintenanceRole` function `inbox_expired_gaps` and escalating each under its own tenant. |
| idempotency | `com.smss.chassis.idempotency.IdempotencyStore` | INCUBATING | smss-chassis#06 | `jdbc(dataSource, clock[, retention])`: key + request hash + response per MFI (tenant from `TenantContext`), 7 days [Default], configurable; `runOnce(key, hash, handler)` runs the handler once per key (a concurrent duplicate waits, then replays), 5xx and exceptions are not stored; `find`/`save`; another hash: 409 IDEMPOTENCY_CONFLICT. |
| idempotency | `com.smss.chassis.idempotency.IdempotencyFilter` | INCUBATING | smss-chassis#06 | Servlet filter for every POST/PATCH (or an `applies` predicate): no/invalid UUID key 400 IDEMPOTENCY_KEY_REQUIRED, replay with `Idempotent-Replayed: true`, 409 IDEMPOTENCY_CONFLICT. Each key is bound to the caller's principal (verified token `sub` via `CallerIdentities`; no token is its own principal): another principal reusing a key gets 409 IDEMPOTENCY_CONFLICT, never a replay. Body cap: `IdempotencyFilter(store, messages, json, applies, maxBodyBytes, maxMultipartBodyBytes)`, defaults `DEFAULT_MAX_BODY_BYTES` 1 MiB and `DEFAULT_MAX_MULTIPART_BODY_BYTES` 10 MiB [Default]; a Content-Length over the cap is refused before reading, otherwise at most cap + 1 bytes are read; over the cap: 413 REQUEST_TOO_LARGE, handler not run. `multipart/*` is not buffered or hashed (the container parses the parts; its `spring.servlet.multipart.*` limits bound a body without Content-Length). Order after the tenant filter (#08) and the security filter chain; exclude `POST /events`. |
| idempotency | `com.smss.chassis.idempotency.IdempotencyTables` | INCUBATING | smss-chassis#06 | `migrationSql(schema)` for Flyway: `idempotency_key`, PK `(mfi_id, idempotency_key)`, tenant-scoped with forced RLS; SELECT/DELETE policies `TO` the service's `MaintenanceRole` only. |
| idempotency | `com.smss.chassis.idempotency.IdempotencyRetentionJob` | INCUBATING | smss-chassis#06 | Deletes expired keys of every MFI in batches (1000 [Default]); `@Scheduled` on `smss.idempotency.retention.cron` (default hourly); runs without tenant, in every placement, through `MaintenanceRole` function `idempotency_purge`. |
| idempotency | `com.smss.chassis.idempotency.StoredResponse` | STABLE | smss-chassis#01 | Replayed status, content type, body. |
| problem+json | `com.smss.chassis.problem.Problem` | INCUBATING | smss-chassis#03 | RFC 9457 body with stable `code`, rule key + version. |
| problem+json | `com.smss.chassis.problem.ProblemCodes` | INCUBATING | smss-chassis#03 | Cross-service codes (catalogue below); more are added by #17. |
| problem+json | `com.smss.chassis.problem.ApiProblemException` | INCUBATING | smss-chassis#03 | Throw from a `@Service`; `ProblemAdvice` renders it. `new ApiProblemException(status, code, args...)` takes title/detail from the catalogue; `ruleBlocked(ruleKey, ruleVersion)` gives 422 RULE_BLOCKED. |
| problem+json | `com.smss.chassis.problem.ProblemAdvice` | INCUBATING | smss-chassis#03 | Base of the service's `@RestControllerAdvice`: every error as problem+json, message per Accept-Language, no internals. |
| problem+json | `com.smss.chassis.problem.ProblemMessages` | INCUBATING | smss-chassis#03 | English/Kiswahili catalogue by code; services add their own bundles. |
| pagination | `com.smss.chassis.api.CursorPageRequest` | INCUBATING | smss-chassis#03 | `?limit&cursor`, default 50, max 500, no unbounded mode (400 INVALID_PAGINATION). |
| pagination | `com.smss.chassis.api.CursorPage` | INCUBATING | smss-chassis#03 | `{"items", "next_cursor"}`; `of(limit+1 rows, request, cursorOf)`. |
| pagination | `com.smss.chassis.api.Cursors` | INCUBATING | smss-chassis#03 | Opaque base64url keyset cursors. |
| optimistic concurrency | `com.smss.chassis.api.IfMatch` | INCUBATING | smss-chassis#03 | `check(ifMatch, version)`: 428 IF_MATCH_REQUIRED, 412 VERSION_CONFLICT; `etag(version)`. |
| payload formats | `com.smss.chassis.json.SmssJsonModule` | INCUBATING | smss-chassis#03 | Jackson 3 module: Money as `"184600.00"` (string only on input), dates ISO-8601, timestamps ISO-8601 UTC with offset. Register as a bean. |
| money | `com.smss.chassis.money.Money` | INCUBATING | smss-chassis#07 | TZS, NUMERIC(18,2): scale 2, at most 16 integer digits (`ArithmeticException` on overflow), no double/float, explicit `RoundingMode` on `of`, `multiply`, `divide`. `parse` accepts only a plain decimal (no exponent, max 20 chars). Operands (amount, factor, divisor) beyond 16 integer digits or 32 decimals are refused before scaling. JSON string format via `SmssJsonModule` (#03). |
| money | `com.smss.chassis.money.MoneyConverter` | INCUBATING | smss-chassis#07 | Auto-applied JPA `AttributeConverter` Money <-> NUMERIC(18,2); declare `@Column(precision = 18, scale = 2)`; NULL <-> null; reads are exact. |
| clock | `com.smss.chassis.clock.SmssClock` | INCUBATING | smss-chassis#11 | `now()`, `today()` (EAT), `system()`, `fixed(...)`. Simulated time (SIM-007) added by #11. |
| event envelope | `com.smss.chassis.event.EventEnvelope` | STABLE | smss-chassis#01 | §18.3 envelope, SRS wire names (`WIRE_FIELDS`, `toWireMap()`); schema `events/EventEnvelope.json`. |
| event envelope | `com.smss.chassis.event.EventTypes` | STABLE | smss-chassis#01 | Event types owned by the chassis. |
| field encryption | `com.smss.chassis.dataprotection.FieldProtector` | INCUBATING | smss-chassis#13 | `vault(VAULT_ADDR, Path.of(VAULT_TOKEN_FILE))` in services (0.3.0, CHANGE-REQUESTS #11): the scoped token is read from the file (`/run/smss-vault/token`), re-read when its modification time or size changes and once more after a 403 before one retry; `vault(VAULT_ADDR, token)` (String) stays for tests. Keys from Vault transit (`smss-field-encryption` aes256-gcm96, `smss-field-search` HMAC), key names read from `secret/smss/shared/field-encryption`, never from configuration. `protect`, `reveal`, `searchHash` (keyed hash, domain-separated per field), `rewrap`, `currentKeyVersion` (FR-SHR-090). Input normalised and bounded (`MAX_INPUT_LENGTH` 64); errors never contain the value. |
| field encryption | `com.smss.chassis.dataprotection.ProtectedColumns` | INCUBATING | smss-chassis#13 | Column convention `<c>_ciphertext`, `<c>_hash`, `<c>_key_version`; `migrationSql(schema, table, column)` for Flyway (ciphertext-only check, index on `(mfi_id, <c>_hash)`). |
| field encryption | `com.smss.chassis.dataprotection.ProtectedFieldRewrapper` | INCUBATING | smss-chassis#13 | Key rotation without downtime: `rewrap(table, idColumn, column, field, batchSize)` re-encrypts the current MFI's rows still on an old key version; hash unchanged, old versions keep decrypting meanwhile. |
| field encryption | `com.smss.chassis.dataprotection.ProtectedField` | STABLE | smss-chassis#01 | NIDA_NUMBER, PHONE, DATE_OF_BIRTH. |
| field encryption | `com.smss.chassis.dataprotection.ProtectedValue` | STABLE | smss-chassis#01 | Ciphertext, keyed hash, key version. |
| masking | `com.smss.chassis.dataprotection.Masker` | INCUBATING | smss-chassis#14 | `of(MaskingPolicy)`; `apply(kind, value, viewer)` (FR-SHR-091): full, masked (policy's visible suffix, other letters/digits `*`) or `REDACTED` (`****`); `maskAudit(entry, fields)` and `loggable(kind, value)` mask audit records and log arguments the same way (as `Viewer.NOBODY`). `unimplemented()` kept for 0.1.0 callers. |
| masking | `com.smss.chassis.dataprotection.MaskingPolicy` | INCUBATING | smss-chassis#14 | Configuration, not code: `load()` = chassis defaults (field-officer PHONE own portfolio only, `never-roles=sector-analyst`, everything else masked) overlaid by the service's classpath `smss/masking-policy.properties`; `with(map)`, `of(map)`, `defaults()`. Keys `default`, `never-roles`, `role.<role>.<KIND or *>`, `visible-suffix.<KIND>`; most permissive role wins unless a never-role is held; bad keys fail fast. |
| masking | `com.smss.chassis.dataprotection.MaskingAccess` | INCUBATING | smss-chassis#14 | REDACTED, MASKED, OWN_PORTFOLIO, FULL. |
| masking | `com.smss.chassis.dataprotection.PersonalData` | INCUBATING | smss-chassis#14 | Annotation on a response record component / field / getter: `@PersonalData(PHONE)`. |
| masking | `com.smss.chassis.dataprotection.PersonalDataModule` | INCUBATING | smss-chassis#14 | Jackson 3 module masking `@PersonalData` fields for `CallerIdentities.current()` (no caller: `Viewer.NOBODY`); register as a bean. `forRecords(masker)` for audit/log mappers. |
| masking | `com.smss.chassis.dataprotection.PortfolioMembership` | INCUBATING | smss-chassis#14 | `isOwnPortfolio(caller, record)`; `byOfficer()` (record `PortfolioScoped` and officer id = token subject), `none()`. |
| masking | `com.smss.chassis.dataprotection.PortfolioScoped` | INCUBATING | smss-chassis#14 | `portfolioOfficerId()` on a response record. |
| masking | `com.smss.chassis.dataprotection.PersonalDataKind` | INCUBATING | smss-chassis#14 | Kinds of personal data. |
| masking | `com.smss.chassis.dataprotection.Viewer` | INCUBATING | smss-chassis#14 | Caller roles and own-portfolio flag; `of(caller, ownPortfolio)`, `NOBODY`, `NO_USER`. |
| audit outbox | `com.smss.chassis.audit.AuditWriter` | UNIMPLEMENTED | smss-chassis#09 | `record(AuditEntry)` into `audit_outbox` in the caller's transaction (D-03). |
| audit outbox | `com.smss.chassis.audit.AuditEntry` | INCUBATING | smss-chassis#09 | Follows audit's record schema once audit#01 publishes it. |
| exception events | `com.smss.chassis.exceptions.ExceptionPublisher` | STABLE | smss-chassis#10 | `outbox(dataSource, outboxPublisher, sourceService, clock)`; `raise(RaisedException)` returns a UUID v7 exception_id, `resolve(exceptionId, resolution, resolvedBy)`; both write to the outbox in the caller's transaction (aggregate `exception`, aggregate_id = exception_id), schemas `events/ExceptionRaised.json`, `events/ExceptionResolved.json` (D-04). Resolving an unknown exception: `IllegalArgumentException`; twice: `IllegalStateException`. SLA in whole seconds. |
| exception events | `com.smss.chassis.exceptions.ExceptionTables` | INCUBATING | smss-chassis#10 | `migrationSql(schema)`: `raised_exception` (exceptions this service raised, last exceptions-recon status), tenant-scoped with forced RLS. |
| exception events | `com.smss.chassis.exceptions.ExceptionStatusHandler` | INCUBATING | smss-chassis#10 | **EXPERIMENTAL / provisional** until exceptions-recon#01 publishes exceptions.StatusChanged (CHANGE-REQUESTS #4): the event type `STATUS_CHANGED` and the fields `EXCEPTION_ID_FIELD` / `STATUS_FIELD` are guesses and may change in a breaking way in any 0.x release. `handle(envelope, onChange)` inside the inbox handler: exceptions.StatusChanged for an exception this service raised for the event's MFI records the status and calls back with `ExceptionStatusChange`; others return `false`. Reads `exception_id` and `status` only until exceptions-recon publishes the schema (CHANGE-REQUESTS #4). Construct with `(dataSource, clock[, producer, maxFutureSkew])`: only envelopes whose `source` is the producer (`DEFAULT_PRODUCER` `exceptions-recon`) and whose `occurred_at` is at most `maxFutureSkew` (`DEFAULT_MAX_FUTURE_SKEW` 5 minutes [Default]) ahead of the service clock are accepted; others throw `IllegalArgumentException` (the inbox rolls back). `(dataSource)` is deprecated (real clock, ignores simulated time). |
| exception events | `com.smss.chassis.exceptions.ExceptionStatusChange` | INCUBATING | smss-chassis#10 | **EXPERIMENTAL / provisional** with `ExceptionStatusHandler`. Exception id, status, type, source record, changed_at, whole payload. |
| exception events | `com.smss.chassis.exceptions.RaisedException` | STABLE | smss-chassis#01 | exception.Raised payload fields. |
| exception events | `com.smss.chassis.exceptions.ExceptionSeverity` | STABLE | smss-chassis#01 | critical, financial, operational (FR-SHR-080). |
| usage reporting | `com.smss.chassis.usage.UsageMeter` | UNIMPLEMENTED | smss-chassis#12 | `count(meter, quantity[, tariffProfile])`; daily `platform.UsageReported`, schema `events/UsageReported.json` (D-23). |
| service-to-service auth | `com.smss.chassis.auth.ServiceTokenProvider` | INCUBATING | smss-chassis#08 | Client-credentials access token (D-14); `clientCredentials(tokenUri, clientId, secret)` from Vault `secret/smss/<service>` (`oauth2.*`). |
| service-to-service auth | `com.smss.chassis.auth.ClientCredentialsTokenProvider` | INCUBATING | smss-chassis#08 | Keycloak client-credentials grant; token cached, refreshed `DEFAULT_REFRESH_SKEW` (30 s [Default], configurable) before `expires_in`; clock via `SmssClock`; `invalidate()`. Errors never carry the secret. |
| service-to-service auth | `com.smss.chassis.auth.ServiceRestClients` | INCUBATING | smss-chassis#08 | `configure(RestClient.Builder, tokens)`: outbound calls carry `Authorization: Bearer` and the correlation ID (`X-Request-Id`). Start from Boot's builder so trace context propagates. |
| service-to-service auth | `com.smss.chassis.auth.ServiceSecurity` | INCUBATING | smss-chassis#08 | `jwtDecoder(issuer, jwkSetUri, audience)` (issuer = realm `smss` only, audience `smss`, well-formed `mfi_id`); `apply(http, decoder[, tenantResolver])`: stateless resource server, actuator health/info/prometheus open (Prometheus scrapes without a token; since 0.3.1), all else authenticated, roles as `ROLE_<role>`, 401/403 problem+json. |
| service-to-service auth | `com.smss.chassis.auth.CallerIdentities` | INCUBATING | smss-chassis#08 | Service layer: `current()`, `require()` (401 UNAUTHENTICATED), `fromJwt(jwt)`; claims `roles`, `mfi_id`, `azp`. |
| service-to-service auth | `com.smss.chassis.auth.CallerIdentity` | INCUBATING | smss-chassis#08 | Verified inbound caller: subject, client, roles, tenant; `hasRole(role)`. |
| service-to-service auth | `com.smss.chassis.auth.CallerContextFilter` | INCUBATING | smss-chassis#08 | Runs the request with the token's `mfi_id` as `TenantContext` (checked with `TenantResolver` when given: 403 TENANT_UNKNOWN). Registered by `ServiceSecurity.apply`. |
| service-to-service auth | `com.smss.chassis.auth.ProblemSecurityHandler` | INCUBATING | smss-chassis#08 | 401 UNAUTHENTICATED (`WWW-Authenticate: Bearer`) / 403 FORBIDDEN as problem+json in the caller's language; never says why a token failed. |
| correlation | `com.smss.chassis.correlation.CorrelationId` | INCUBATING | smss-chassis#08 | Correlation ID (§18.3 `correlation_id`) in header `X-Request-Id` and MDC `correlation_id`; `current()`, `callWith`/`runWith` for consumers and jobs; `LOG_PATTERN` for `logging.pattern.correlation` (trace ID, span ID, correlation ID). |
| correlation | `com.smss.chassis.correlation.CorrelationIdFilter` | INCUBATING | smss-chassis#08 | Inbound: takes or creates the correlation ID (unsafe values replaced), echoes it, MDC for the request; trace ID from `traceparent` when no tracer set one. Registered by `ServiceSecurity.apply`. |
| workflows | `com.smss.chassis.workflow.SmssTemporal` | INCUBATING | smss-chassis#16 | Worker bootstrap (D-24, D-32 d): `serviceStubs(target(env))` (`TEMPORAL_ADDRESS`, default `temporal:7233`), `client(stubs, namespace(env))` (`TEMPORAL_NAMESPACE`, default `smss`), `workerFactory(client)`; tenant interceptors carry `TenantContext` in header `smss-mfi-id` from the start call to the workflow, activities, local activities, child workflows and continue-as-new. No header: no tenant (zero rows). |
| workflows | `com.smss.chassis.workflow.WorkflowIds` | INCUBATING | smss-chassis#16 | Deterministic IDs `<type>:<mfi_id>:<business-key>`: `of(type, mfiId, key)`, `forCurrentTenant(type, key)`, `mfiOf(id)`. |
| workflows | `com.smss.chassis.workflow.WorkflowStarter` | INCUBATING | smss-chassis#16 | `startOnce(client, iface, options, wf -> WorkflowClient.start(wf::run, args))`: one workflow per business key; a second start returns the existing run. Needs a tenant and an ID from `WorkflowIds` for that tenant. |
| workflows | `com.smss.chassis.workflow.StartedWorkflow` | INCUBATING | smss-chassis#16 | workflow ID, run ID, `started` (false: existing run). |
| workflows | `com.smss.chassis.workflow.TaskQueues` | INCUBATING | smss-chassis#16 | Task queue naming `<service>.<purpose>` (kebab-case), e.g. `loan-servicing.payout`. |
| workflows | `com.smss.chassis.workflow.WorkflowConventions` | INCUBATING | smss-chassis#16 | [Default] retry policy and timeouts, each overridable per workflow (`Consumer` overloads): activity start-to-close 30 s, schedule-to-close 10 min, retry 1 s x2 up to 1 min, 10 attempts, `IllegalArgumentException`/`MissingTenantException` not retried; workflow task timeout 10 s, no execution timeout, ID reuse REJECT_DUPLICATE. |
| workflows | `com.smss.chassis.workflow.ActivityIdempotency` | INCUBATING | smss-chassis#16 | `currentKey()`: the activity's Idempotency-Key, the same on every retry (UUID v3 of namespace, workflow ID, run ID, activity ID). `jdbc(dataSource, clock[, retention])`; `runOnce(key, work)` claims the key in `idempotency_key` in the caller's transaction with the entity and outbox row, so a retry after a crash writes nothing (returns `false`). |
| library | `com.smss.chassis.ChassisInfo` | STABLE | smss-chassis#01 | `version()` of the jar on the classpath. |
| library | `com.smss.chassis.Api` | STABLE | smss-chassis#01 | Stability annotation on every public type. |
| library | `com.smss.chassis.Stability` | STABLE | smss-chassis#01 | The levels above. |
| library | `com.smss.chassis.NotYetImplementedException` | STABLE | smss-chassis#01 | Thrown by UNIMPLEMENTED entry points; `capability()`, `ticket()`. |

`com.smss.chassis.internal` is not API and may change in any version.

## Workflows (Temporal, D-24, D-32 d, smss-chassis#16)

Workflows and activities live in the service's `.workflow` package and call `@Service` classes (D-32 d).
The chassis compiles against `io.temporal:temporal-sdk` 1.41.1 as `compileOnly`: a workflow service adds
`implementation("io.temporal:temporal-sdk:1.41.1")` itself; the POM stays dependency-free.

| Convention | Default | Override |
|---|---|---|
| Server / namespace | `temporal:7233` / `smss` (Compose) | `TEMPORAL_ADDRESS` / `TEMPORAL_NAMESPACE` |
| Task queue | `<service>.<purpose>`, e.g. `finance.period-close` (`TaskQueues.name`) | none: one queue per service and purpose |
| Workflow ID | `<type>:<mfi_id>:<business-key>` (`WorkflowIds`) | none: always deterministic |
| ID reuse | REJECT_DUPLICATE: a business key runs once; `startOnce` returns the existing run | `workflowOptions(queue, id, b -> b.setWorkflowIdReusePolicy(...))`, e.g. ALLOW_DUPLICATE_FAILED_ONLY |
| Workflow timeouts | workflow task 10 s; no execution/run timeout (waits for people use timers) | `workflowOptions(..., b -> ...)` |
| Activity timeouts | start-to-close 30 s, schedule-to-close 10 min | `activityOptions(b -> ...)` |
| Activity retry | initial 1 s, backoff 2.0, max interval 1 min, 10 attempts; `IllegalArgumentException`, `MissingTenantException` not retried | `activityOptions(b -> b.setRetryOptions(RetryOptions.newBuilder(retryOptions())...))` |
| Tenant | `TenantContext` of the starter, header `smss-mfi-id`, restored after every call | none |
| Activity Idempotency-Key | `ActivityIdempotency.currentKey()`; `runOnce` in the entity + outbox transaction; also sent as `Idempotency-Key` on calls to other services | retention 7 days [Default] |

Test kit (test fixtures): `com.smss.chassis.testing.TemporalTestKit.start([initialTime])` runs the
in-process Temporal test server with time skipping and the production interceptors; `newWorker(queue)`,
`startWorkers()`, `client()`, `now()`, `sleep(duration)`. Brings `io.temporal:temporal-testing`.

## HTTP conventions (§18.1, smss-chassis#03)

Problem body (`application/problem+json`, RFC 9457; `null` members are left out):

```json
{"type": "about:blank", "title": "Blocked by a rule", "status": 422,
 "detail": "The request was blocked by rule LND-MAX-EXPOSURE (version 3).",
 "instance": "/api/loan-servicing/v1/loans", "code": "RULE_BLOCKED",
 "rule_key": "LND-MAX-EXPOSURE", "rule_version": 3,
 "errors": [{"field": "amount", "code": "NotNull"}]}
```

`errors` appears only for bean-validation failures and never carries the rejected value. Title and
detail follow `Accept-Language` (`sw` gives Kiswahili, anything else English).

| Code | Status | When |
|---|---|---|
| SOD_VIOLATION | service-chosen (usually 409/403) | Maker and checker are the same person |
| RULE_BLOCKED | 422 | A rule decision blocked the request; carries `rule_key`, `rule_version` |
| INVALID_TRANSITION | service-chosen (usually 409) | State does not allow the action |
| PERIOD_CLOSED | service-chosen (usually 409) | Accounting period closed |
| IDEMPOTENCY_CONFLICT | 409 | Idempotency-Key reused with a different method, path, query or body, or by a different principal (#06) |
| IDEMPOTENCY_KEY_REQUIRED | 400 | POST/PATCH without a UUID Idempotency-Key (#06) |
| REQUEST_TOO_LARGE | 413 | Request body over the `IdempotencyFilter` cap (#06) |
| VERSION_CONFLICT | 412 / 409 | Stale If-Match (412) or lost `@Version` race (409) |
| IF_MATCH_REQUIRED | 428 | Update without If-Match |
| INVALID_PAGINATION | 400 | limit outside 1..500 or unreadable cursor |
| VALIDATION_FAILED | 400 | Bean validation, unreadable body, bad parameter or header |
| UNAUTHENTICATED, FORBIDDEN, NOT_FOUND, METHOD_NOT_ALLOWED, NOT_ACCEPTABLE, UNSUPPORTED_MEDIA_TYPE, RATE_LIMITED | 401, 403, 404, 405, 406, 415, 429 | Framework errors by status |
| REQUEST_REJECTED | other 4xx | No more specific code |
| INTERNAL_ERROR | 5xx | Unexpected; details only in the server log |

- Lists: `?limit=50&cursor=...` (max 500); response `{"items": [...], "next_cursor": "..." | null}`.
- Updates: response `ETag: "<version>"`, request `If-Match: "<version>"` (`W/"5"` and bare `5` accepted).
- Payloads: money `"184600.00"` (JSON numbers refused), dates `"2026-12-05"`, timestamps
  `"2026-12-05T07:30:00Z"` (UTC with offset). Problem and pagination members are snake_case.

## Events (JSON Schema 2020-12, `events/`)

| Event | Schema | Version | Decision |
|---|---|---|---|
| §18.3 envelope (every event) | `events/EventEnvelope.json` | 1 | D-30 |
| exception.Raised | `events/ExceptionRaised.json` | 1 | D-04 |
| exception.Resolved | `events/ExceptionResolved.json` | 1 | D-04 |
| platform.UsageReported | `events/UsageReported.json` | 1 | D-23 |

Schema `$id`s use the prefix `https://smss.local/contracts/<owner>/`; it is an identifier only and
is never fetched (INT-005). Event schemas reference the envelope with a relative `$ref`.

## Outbox table (§17.1, D-30, smss-chassis#04)

Created in every service schema by `OutboxTables.migrationSql(schema)`; cdc-relay captures its
inserts. One row per event; the envelope fields keep their §18.3 wire names, except the primary key:

| Column | Type | Envelope field |
|---|---|---|
| id | uuid (v7) PK | `event_id` |
| mfi_id | uuid NOT NULL (RLS key) | `mfi_id` |
| aggregate_type | text NOT NULL | (none; §17.1 column) |
| aggregate_id | text NOT NULL | `aggregate_id` |
| aggregate_seq | bigint NOT NULL, >= 1, unique per (mfi_id, aggregate_id) | `aggregate_seq` |
| event_type | text NOT NULL | `event_type` |
| event_version | int NOT NULL | `event_version` |
| source | text NOT NULL | `source` |
| occurred_at | timestamptz NOT NULL | `occurred_at` |
| value_date | date | `value_date` |
| correlation_id | text | `correlation_id` |
| idempotency_key | text | (none; §17.1 column, not yet filled) |
| payload | jsonb NOT NULL (a JSON object) | `payload` |

`outbox_aggregate_seq (mfi_id, aggregate_id, last_seq)` holds the last sequence per aggregate and is
never cleaned. Only the owning service deletes outbox rows (`OutboxRetentionJob`, decision proposal
G6); the relay never does. The job reaches old rows of every MFI only through the
`MaintenanceRole` function `outbox_purge` (cutoff passed as a typed `timestamptz` argument); no RLS
policy opens rows to a tenantless session. The function itself refuses any cutoff later than the
database's `now()` minus the minimum outbox retention fixed at provisioning (48 hours [Default], never
below the relay's 24-hour retry window), and only acts on schemas on its allowlist.

**Retention is by age, not by delivery.** G6 asks to delete only DELIVERED rows, but delivery state
lives in cdc-relay and is not knowable to the owning service; the chassis does not invent a delivery
flag. A row is deleted once it is older than the retention (7 days [Default]), delivered or not.
Every service must therefore configure the retention longer than cdc-relay's whole delivery and
retry window (including the longest outage it is expected to ride out); otherwise an undelivered
event can be purged and lost.

## Inbox and `POST /events` (§17.1, §18.3, D-30, smss-chassis#05)

Created in every consuming service schema by `InboxTables.migrationSql(schema)`:

| Column | Type | Notes |
|---|---|---|
| mfi_id | uuid NOT NULL (RLS key) | envelope `mfi_id` |
| consumer | text NOT NULL | the consuming package name |
| event_id | uuid NOT NULL | envelope `event_id` |
| processed_at | timestamptz NOT NULL | from `SmssClock` |

Primary key `(mfi_id, consumer, event_id)`. Every service exposes `POST /events` for cdc-relay with
`EventsEndpoint.receive`: only the relay's client-credentials token (client `cdc-relay`, no tenant)
is accepted; the response is 204 only after the inbox row and the handler's work committed, 204 for
a redelivery, non-2xx (problem+json) when the handler fails, so the relay retries.

Per-aggregate ordering and gap handling (§18.3, OI-17, smss-chassis#10) are opt-in: build the
endpoint with an `OrderedInbox` (`EventsEndpoint(orderedInbox, consumer)`) and add
`InboxTables.orderingMigrationSql(schema)`, the outbox and `ExceptionTables.migrationSql(schema)`.
`inbox_aggregate_seq (mfi_id, consumer, aggregate_id, last_seq)` keeps the last processed sequence;
`inbox_parked (mfi_id, consumer, event_id, aggregate_id, aggregate_seq, envelope, parked_at,
exception_id)` holds events ahead of a gap. A held event is answered 204 (it is in the inbox) and is
processed, in order, in the transaction of the event that fills the gap. `InboxGapEscalationJob`
raises exception.Raised `EVENT_SEQUENCE_GAP` (source record `event` / event_id) once for each held
event older than the gap timeout (5 minutes [Default]); if the gap fills later, the event is processed
and that exception resolved. Use ordering only where the consumer receives every event of the
aggregate (all its event types): the producer numbers them all, so a filtered subscription has gaps
that never fill. The sweep runs in every placement (shared schema, each level-2 schema and level-3
database the `TenantDirectory` lists) and finds held events only through the `MaintenanceRole`
function `inbox_expired_gaps`; each escalation then runs under the event's own tenant.

## Idempotency-Key (§18.1, smss-chassis#06)

Created in every service schema by `IdempotencyTables.migrationSql(schema)`:

| Column | Type | Notes |
|---|---|---|
| mfi_id | uuid NOT NULL (RLS key) | tenant from the token; keys are scoped per MFI |
| idempotency_key | uuid NOT NULL | `Idempotency-Key` header |
| request_hash | text NOT NULL | SHA-256 of method, path, query and body |
| status | int | stored response status (5xx never stored) |
| content_type | text | stored response content type |
| body | bytea | stored response body |
| created_at | timestamptz NOT NULL | from `SmssClock` |
| expires_at | timestamptz NOT NULL | created_at + retention (7 days [Default]) |

Primary key `(mfi_id, idempotency_key)`. An expired key is free again. A replay returns only the stored
status, content type and body, plus `Idempotent-Replayed: true`.
