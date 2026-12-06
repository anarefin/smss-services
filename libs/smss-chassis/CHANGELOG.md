# smss-chassis changelog

Semantic versioning (D-16). MAJOR: any breaking change to the public API, that is removing or
changing a line of `libs/smss-chassis/contracts/public-api.txt` or a breaking event schema change, also
while in 0.x (the next breaking release after 0.x is 1.0.0). MINOR: new API or an UNIMPLEMENTED
entry point that becomes implemented. PATCH: fixes only. `ApiCompatibilityTest` fails a breaking
change unless the MAJOR version went up.

Each service pins its own version in `services/<name>/gradle/smss.versions.toml` and upgrades on
its own schedule. Read the upgrade notes of every version between yours and the target.

## [0.3.1] - 2026-12-05

### Fixed
- **`ServiceSecurity.PUBLIC_PATHS` now includes `/actuator/prometheus`** (NFR-OPS-001). Prometheus
  scrapes `/actuator/prometheus` on the internal Compose network without a token (platform-compose
  job `smss-metrics`), so a service that installed `ServiceSecurity` answered 401 and showed its
  metrics, and the `ServiceDown` alert, as down. APISIX routes only `/api/<service>/*`, so actuator
  paths stay unreachable from outside.

### Upgrade notes
- None beyond the version pin.

## [0.3.0] - 2026-12-05

### Security (review fixes: purge/sweep via SECURITY DEFINER, all placements, RLS isolation tests)
- **Maintenance functions bounded (min retention, schema allowlist).** The service role could call the
  SECURITY DEFINER functions with any arguments: `outbox_purge(cutoff => 'infinity')` deleted every
  MFI's outbox rows, undelivered ones included; `target_schema` was caller-chosen; the idempotency
  purge and the gap function were unbounded. Now: `outbox_purge` raises for a cutoff later than the
  database `now()` minus the minimum outbox retention fixed at provisioning
  (`MaintenanceRole.DEFAULT_MIN_OUTBOX_RETENTION` 48 hours [Default], never below
  `RELAY_RETRY_WINDOW` 24 hours); `idempotency_purge` deletes only keys with `expires_at <= now()`;
  `inbox_expired_gaps` returns only events held before `now()` minus the gap timeout floor
  (`DEFAULT_GAP_TIMEOUT_FLOOR` 1 minute [Default]) and at most `MAX_ROWS_CEILING` rows; `max_rows`
  above `MAX_ROWS_CEILING` (10000) raises and the retention jobs refuse such a batch size. Every
  function raises for a `target_schema` not in the allowlist `<role>_maintenance.target_schemas`
  (owned by the maintenance role), filled by the table migrations through `register_target_schema`
  (schemas owned by the service role only) or by the new
  `MaintenanceRole.provisioningSql(serviceRole, minOutboxRetention, gapTimeoutFloor, targetSchemas...)`.
  Upgrade: re-run `provisioningSql`, then the table migrations (or list the schemas in
  `provisioningSql`), or the jobs fail with `not a maintenance target`. The bounds use the database
  clock: with simulated time ahead of real time, the outbox job fails until real time catches up.
- **Tenancy hole closed.** The setting-keyed RLS policies of the 0.3.0 snapshots
  (`outbox_retention_read/delete` on `app.outbox_purge_before`, `idempotency_retention_read/delete`
  on `app.idempotency_purge_before`, `inbox_parked_gap_sweep_read` on `app.inbox_gap_before`) let any
  tenantless session read or delete every MFI's rows by setting the value itself. They are gone (the
  migrations drop them), and so are the constants `OutboxTables.PURGE_BEFORE_SETTING` /
  `RETENTION_READ_POLICY` / `RETENTION_DELETE_POLICY`, the same three on `IdempotencyTables`, and
  `InboxTables.GAP_BEFORE_SETTING` / `GAP_SWEEP_READ_POLICY` (never released).
- New `tenant.MaintenanceRole`: `provisioningSql(serviceRole)` (superuser, once per database) creates
  the sealed role and schema `<serviceRole>_maintenance` (NOLOGIN, no members, no BYPASSRLS) with the
  SECURITY DEFINER functions `outbox_purge`, `idempotency_purge` and `inbox_expired_gaps`. They refuse
  a tenant session, take the cutoff as a typed argument, are executable only by the service role and
  return only a count or (mfi_id, consumer, event_id). The table migrations grant that role access
  through policies `TO` it only; they fail if it was not provisioned.
- `OutboxRetentionJob`, `IdempotencyRetentionJob` and the gap sweep (`OrderedInbox.escalateExpiredGaps`,
  `InboxGapEscalationJob`) call those functions and now run in every placement of the service's
  `DataSource` built with `TenantDataSource.wrap(shared, directory, dedicatedDatabases)`: the shared
  schema, every level-2 schema and every level-3 database that the new
  `TenantDirectory.placements()` (default: none) lists. `CachingTenantDirectory.placements()` reads
  through. The cutoff is passed as a typed `timestamptz`, no longer as an ISO string.
- `RlsTestHarness`: `createServiceSchema` and `createDedicatedDatabase` provision the maintenance role;
  new `assertMaintenanceRoleSealed(serviceRole)`; `assertTenantScoped` / `assertSchemaCompliant` accept
  a policy that ignores `app.mfi_id` only when it is `TO` a sealed maintenance role.
- Outbox retention stays age-based (G6 "delivered only" is not knowable to the service): public-api.md
  states that the retention must exceed cdc-relay's delivery and retry window.
- `ExceptionStatusHandler` / `ExceptionStatusChange` are marked EXPERIMENTAL / provisional until
  exceptions-recon#01 publishes exceptions.StatusChanged (CHANGE-REQUESTS #4); `ExceptionRaised.json`
  no longer describes exceptions-recon's own event.
- `FieldProtector.vault(URI, Path tokenFile)` (CHANGE-REQUESTS #11): reads the scoped Vault token from
  `VAULT_TOKEN_FILE` (`/run/smss-vault/token`), re-reads it when the file changes and once after a
  403 before one retry. The String overload stays for tests.

### Security (review fixes: idempotency principal binding, body cap, exception event source check)
- `IdempotencyFilter` binds every stored key to the caller's principal (the verified token's `sub`
  from `CallerIdentities`; no token counts as its own principal) through the request hash. Another
  principal reusing a key gets 409 problem+json `IDEMPOTENCY_CONFLICT`; a stored response is never
  replayed across principals.
- `IdempotencyFilter` no longer reads the whole body: new constructor
  `IdempotencyFilter(store, messages, json, applies, maxBodyBytes, maxMultipartBodyBytes)`, defaults
  `DEFAULT_MAX_BODY_BYTES` (1 MiB) and `DEFAULT_MAX_MULTIPART_BODY_BYTES` (10 MiB) [Default]. A
  Content-Length over the cap is refused up front, otherwise at most cap + 1 bytes are read; over the
  cap the answer is 413 problem+json with the new stable code `ProblemCodes.REQUEST_TOO_LARGE`
  (English and Kiswahili messages). `multipart/*` requests are not buffered or hashed (their parts
  stay readable by the container); only the declared Content-Length is checked against the multipart cap.
- `ExceptionStatusHandler` accepts exceptions.StatusChanged only from the configured producer
  (`DEFAULT_PRODUCER` = `exceptions-recon`) and only when `occurred_at` is at most the configured skew
  (`DEFAULT_MAX_FUTURE_SKEW` = 5 minutes [Default]) ahead of the service clock; other events throw
  `IllegalArgumentException`. New constructors `(dataSource, clock)` and
  `(dataSource, clock, producer, maxFutureSkew)`; `(dataSource)` is deprecated (real clock).
- Upgrade notes: register the filter after the security filter chain so the principal is known.
  A request body over 1 MiB that used to pass is now 413: raise the cap per service if needed.
  Pass the service's `SmssClock` to `ExceptionStatusHandler` (SIM-007).

### Added (smss-chassis#16, D-24, D-32 d: Temporal workers and workflow conventions)
- New package `com.smss.chassis.workflow` (INCUBATING), compiled against `io.temporal:temporal-sdk`
  1.41.1 as `compileOnly`.
- `SmssTemporal`: worker bootstrap against the Compose Temporal server. `target(env)` (`TEMPORAL_ADDRESS`,
  default `temporal:7233`), `namespace(env)` (`TEMPORAL_NAMESPACE`, default `smss`), lazy
  `serviceStubs(target)`, `client(stubs, namespace)`, `workerFactory(client)`, `clientOptions(namespace)`,
  `workerFactoryOptions()`, `tenantClientInterceptor()`, `tenantWorkerInterceptor()`. The interceptors
  carry `TenantContext` in the Temporal header `smss-mfi-id` (`TENANT_HEADER`) from the start call (and
  signal-with-start) into the workflow and on to activities, local activities, child workflows and
  continue-as-new; workflow, signal, update and activity code runs inside `TenantContext.callAs`, so
  the tenant never leaks to the next task on a reused worker thread. No header: no tenant (zero rows).
- `WorkflowIds`: deterministic workflow IDs `<type>:<mfi_id>:<business-key>` (`of`,
  `forCurrentTenant`, `mfiOf`).
- `WorkflowStarter.startOnce(client, iface, options, start)` + `StartedWorkflow`: one workflow per
  business key; a second start (running, or closed under REJECT_DUPLICATE) returns the existing run with
  `started = false`. Refuses an ID not built by `WorkflowIds` for the current tenant.
- `TaskQueues.name(service, purpose)`: task queue naming `<service>.<purpose>`.
- `WorkflowConventions`: [Default] activity start-to-close 30 s, schedule-to-close 10 min, retry 1 s
  doubling to 1 min, 10 attempts, `IllegalArgumentException` and `MissingTenantException` not retried;
  workflow task timeout 10 s, no execution timeout, ID reuse REJECT_DUPLICATE. `retryOptions()`,
  `activityOptions([overrides])`, `workflowOptions(queue, id[, overrides])`.
- `ActivityIdempotency`: `currentKey()` (stable across retries: UUID v3 of namespace, workflow ID,
  run ID, activity ID), `keyOf(...)`, `jdbc(dataSource, clock[, retention])` (7 days [Default]).
  `runOnce(key, work)` claims the key in `idempotency_key` in the caller's transaction, so the entity,
  the outbox row and the key commit together and a retry after a crash writes nothing (`false`). Same
  rules as the outbox: refused outside a transaction on that `DataSource`, needs a tenant; a key held by
  an HTTP request is 409 IDEMPOTENCY_CONFLICT; an expired key is free again.
- Test fixtures: `com.smss.chassis.testing.TemporalTestKit` (in-process Temporal test server with time
  skipping, chassis interceptors, namespace `smss`): `start([initialTime])`, `newWorker`, `startWorkers`,
  `client`, `now`, `sleep`, `environment`. The test-fixtures variant now brings
  `io.temporal:temporal-sdk` and `io.temporal:temporal-testing` 1.41.1.

### Added (smss-chassis#14, FR-SHR-091: role-based masking of personal data)
- `Masker` is implemented (was UNIMPLEMENTED, now INCUBATING): `Masker.of(MaskingPolicy)`.
  `apply(kind, value, viewer)` returns the value in full, masked (the policy's visible suffix kept,
  every other letter/digit `*`, separators kept; a value no longer than the suffix is redacted whole)
  or `Masker.REDACTED` (`****`). New `maskAudit(entry, fields)` masks the named `before`/`after`
  values of an `AuditEntry` and `loggable(kind, value)` gives a log argument printing the masked form,
  both as `Viewer.NOBODY` (no roles, no portfolio) sees it. `unimplemented()` is kept.
- `MaskingPolicy`: who sees what is configuration, not code. `load()` reads the chassis defaults
  (`com/smss/chassis/dataprotection/masking-policy.properties`: `default=MASKED`,
  `never-roles=sector-analyst`, `role.field-officer.PHONE=OWN_PORTFOLIO`, `visible-suffix.PHONE=3`,
  `visible-suffix.NIDA_NUMBER=4`) and then the service's optional classpath
  `smss/masking-policy.properties`, whose keys replace the defaults; also `defaults()`, `of(map)`,
  `with(map)`. Keys `default`, `never-roles`, `role.<role>.<KIND>` / `role.<role>.*`,
  `visible-suffix.<KIND>` (0..4); unknown keys/values throw `IllegalArgumentException`. A caller gets
  the most permissive access among its roles, except that holding a never-role redacts every kind.
- `MaskingAccess` (REDACTED, MASKED, OWN_PORTFOLIO, FULL), `@PersonalData(kind)` for response fields,
  `PortfolioScoped` (`portfolioOfficerId()`), `PortfolioMembership` (`byOfficer()`, `none()`, or the
  service's own).
- `PersonalDataModule(masker, portfolio[, callerSupplier])`: Jackson 3 module masking every
  `@PersonalData` property for `CallerIdentities.current()` (no caller: `Viewer.NOBODY`); register it as
  a bean. `PersonalDataModule.forRecords(masker)` masks as `Viewer.NOBODY`, for audit values and logs.
- `Viewer.of(caller, ownPortfolio)`, `Viewer.NOBODY`, `Viewer.NO_USER`.
- Upgrade note: role names are the Keycloak realm roles (`field-officer`, `sector-analyst`, ...). Roles
  without a rule now see personal data masked; a service whose callers need more (for example a
  branch manager, or another service reading a phone to send an SMS) grants it in its
  `smss/masking-policy.properties`. smss-chassis#09 (`AuditWriter`) should call `maskAudit` before
  writing.

### Added (smss-chassis#13, FR-SHR-090: field-level encryption with keyed-hash search)
- `FieldProtector` is implemented (was UNIMPLEMENTED, now INCUBATING): `FieldProtector.vault(vaultAddress,
  token)` (or a token `Supplier`). Keys come from Vault transit only (platform-compose#02): the key
  names are read from the KV secret `secret/smss/shared/field-encryption` (`transit-mount`,
  `encryption-key` = `smss-field-encryption` aes256-gcm96, `search-hash-key` = `smss-field-search`
  HMAC-SHA-256); no key or key name is configured in the service. Fails fast (`IllegalStateException`
  naming the HTTP status, never the token) when Vault refuses.
- `protect` encrypts (randomised, `vault:vN:` ciphertext, `keyVersion` `vN`) and returns the keyed hash;
  `searchHash` gives the same hash for exact-match search (domain-separated per field); `reveal`
  decrypts any enabled key version. New members `rewrap(field, value)` (new key version, plaintext
  never leaves Vault, hash unchanged), `currentKeyVersion()` and `MAX_INPUT_LENGTH` (64).
- Input is checked for length before anything else and normalised so written variants match: NIDA
  number without spaces/hyphens, upper case, `[0-9A-Z]{1,32}`; phone without spaces, hyphens, dots and
  parentheses, `+?[0-9]{4,15}`; date of birth strict ISO `yyyy-MM-dd` and a real calendar date.
  `reveal` returns the normalised form. Errors (`IllegalArgumentException`) never contain the value;
  a stored value that is not Vault ciphertext is refused without echoing it.
- `ProtectedColumns`: column convention `<c>_ciphertext`, `<c>_hash`, `<c>_key_version` and
  `migrationSql(schema, table, column)` (repeatable Flyway SQL: the columns, a check that the
  ciphertext column holds only Vault ciphertext, index on `(mfi_id, <c>_hash)`).
- `ProtectedFieldRewrapper(dataSource, protector).rewrap(table, idColumn, column, field, batchSize)`:
  after a key rotation re-encrypts the current MFI's rows still on an old key version, in keyset
  batches (max `MAX_BATCH_SIZE` 10000), one short update per row guarded by the old ciphertext.
  Reads and searches keep working throughout (no downtime). Needs `TenantContext`.

### Added (smss-chassis#07, §17.1, §21.4 as amended by D-28 / D-32)
- `MoneyConverter`: auto-applied JPA `AttributeConverter`, Money <-> NUMERIC(18,2), exact on read
  (a stored value with more than two decimals or 16 integer digits is refused, never rounded).
- `Money.divide(BigDecimal, RoundingMode)`; `Money.PRECISION` (18).
- Every Money factory and operation refuses a value beyond NUMERIC(18,2) (more than 16 integer
  digits) with `ArithmeticException`, so nothing is truncated on the way to the database.

### Added (smss-chassis#04, §17.1 outbox, §18.3 envelope, D-30)
- `OutboxPublisher` is implemented (was UNIMPLEMENTED, now STABLE): `OutboxPublisher.jdbc(dataSource,
  source, clock, json, correlationId)`. `publish(OutboxMessage)` writes the outbox row in the caller's
  transaction and refuses to run without an active Spring transaction on that `DataSource` (JPA or
  JDBC transaction manager). The row holds the full §18.3 envelope: `event_id` UUID v7 (time-ordered),
  `mfi_id` from `TenantContext` (none: `MissingTenantException`), `aggregate_seq` 1, 2, 3... per
  (mfi_id, aggregate_id) with no gaps under concurrent writers or rollbacks, `occurred_at` from
  `SmssClock` (truncated to microseconds), `correlation_id` from the supplier. Payload must serialise
  to a JSON object.
- `OutboxMessage(eventType, eventVersion, aggregateType, aggregateId, valueDate, payload)`: the
  publisher assigns `aggregate_seq`.
- `OutboxTables.migrationSql(schema)`: Flyway SQL for `outbox` and `outbox_aggregate_seq` with
  `mfi_id uuid NOT NULL`, forced RLS and the `tenant_isolation` policy, plus the retention policies.
- `OutboxRetentionJob` (decision proposal G6): deletes the service's own outbox rows older than the
  retention (7 days [Default]) in batches (1000 [Default]); `@Scheduled` on
  `smss.outbox.retention.cron` (default `0 17 * * * *`); runs without tenant only.
- Test fixtures: `OutboxTestSupport.envelopes(dataSource, aggregateId)` and
  `schemaErrors(schemaId, json)` for producer contract tests against published JSON Schemas.

### Added (smss-chassis#05, §17.1 inbox, §18.3 consumer rules, D-30)
- `InboxGuard` is implemented (was UNIMPLEMENTED, now STABLE): `InboxGuard.jdbc(dataSource,
  transactionManager, clock)`. `handleOnce(consumer, envelope, handler)` starts and commits its own
  transaction with `TenantContext` set from the envelope's `mfi_id`, inserts the inbox row
  (consumer, event_id, processed_at from `SmssClock`) and then runs the handler in the same
  transaction. A redelivered event_id returns `false` without running the handler (concurrent
  duplicates included); a handler exception rolls the inbox row back and propagates. Refused
  (`IllegalStateException`) inside an active transaction, so the commit always precedes the 2xx.
- `EventsEndpoint`: body of a consumer's `POST /events` controller. `receive(caller, body, handler)`
  accepts only the relay's service account (`RELAY_CLIENT_ID` = `cdc-relay`, configurable; 401
  UNAUTHENTICATED without a caller, 403 FORBIDDEN otherwise), reads the §18.3 envelope with
  `readEnvelope(JsonNode)` (400 VALIDATION_FAILED when malformed; unknown envelope and payload fields
  ignored; payload handed over as a `JsonNode`) and answers 204 after the commit, also for a
  redelivery.
- `InboxTables.migrationSql(schema)`: Flyway SQL for `inbox (mfi_id, consumer, event_id,
  processed_at)`, primary key `(mfi_id, consumer, event_id)`, `mfi_id uuid NOT NULL`, forced RLS and
  the `tenant_isolation` policy.

### Added (smss-chassis#06, §18.1 Idempotency-Key)
- `IdempotencyStore` is implemented (was UNIMPLEMENTED, now INCUBATING): `IdempotencyStore.jdbc(dataSource,
  clock)` and `jdbc(dataSource, clock, retention)` (7 days [Default], configurable). Keys are scoped per
  MFI (`TenantContext`; none: `MissingTenantException`). New `runOnce(key, requestHash, handler)` runs the
  handler at most once per key: a concurrent request with the same key waits for the first and gets its
  stored response; 5xx responses and handler exceptions are not stored. `find`/`save` throw 409
  IDEMPOTENCY_CONFLICT for another request hash. Expired keys are free again.
- `IdempotencyFilter`: servlet filter for every POST/PATCH (or an `applies` predicate). Missing or
  non-UUID key: 400 problem+json `IDEMPOTENCY_KEY_REQUIRED`; replay: stored status, content type and body
  with `Idempotent-Replayed: true`; same key with another method, path, query or body: 409
  `IDEMPOTENCY_CONFLICT`. Register it after the tenant filter; exclude `POST /events`.
- `IdempotencyTables.migrationSql(schema)`: Flyway SQL for `idempotency_key`, primary key
  `(mfi_id, idempotency_key)`, `mfi_id uuid NOT NULL`, forced RLS, `tenant_isolation`, retention policies.
- `IdempotencyRetentionJob`: deletes expired keys of every MFI in batches (1000 [Default]);
  `@Scheduled` on `smss.idempotency.retention.cron` (default `0 23 * * * *`); runs without tenant only.
- `ProblemCodes.IDEMPOTENCY_KEY_REQUIRED` (400) with English and Kiswahili messages.

### Added (smss-chassis#08, D-14: service-to-service client-credentials JWT)
- `ServiceTokenProvider` is implemented (was UNIMPLEMENTED, now INCUBATING):
  `ServiceTokenProvider.clientCredentials(tokenUri, clientId, clientSecret)`.
- `ClientCredentialsTokenProvider`: Keycloak client-credentials grant, token cached and refreshed
  `DEFAULT_REFRESH_SKEW` (30 s [Default], configurable) before `expires_in`, time from `SmssClock`,
  `invalidate()`; failures name client and HTTP status, never the secret or response body.
- `ServiceRestClients.configure(RestClient.Builder, tokens)` / `interceptor(tokens)`: outbound calls
  carry `Authorization: Bearer <token>` and the correlation ID header `X-Request-Id`.
- `ServiceSecurity.jwtDecoder(issuerUri, jwkSetUri, audience)`: accepts only realm `smss` (exact
  issuer), audience `smss` (`DEFAULT_AUDIENCE`), unexpired, keys from the JWK set, well-formed
  `mfi_id`. `ServiceSecurity.apply(http, decoder[, tenantResolver])`: stateless resource server,
  `/actuator/health/**` and `/actuator/info` open, everything else authenticated, realm roles as
  `ROLE_<role>`, 401/403 as problem+json.
- `CallerIdentities.current()` / `require()` / `fromJwt(jwt)` for the service layer;
  `CallerIdentity.hasRole(role)`; `CallerContextFilter` runs the request with the token's `mfi_id`
  as `TenantContext` (optionally checked with `TenantResolver`); `ProblemSecurityHandler`
  (401 UNAUTHENTICATED with `WWW-Authenticate: Bearer`, 403 FORBIDDEN, English/Kiswahili).
- `com.smss.chassis.correlation`: `CorrelationId` (header `X-Request-Id`, MDC `correlation_id`,
  `callWith`/`runWith`, `LOG_PATTERN` with trace ID, span ID and correlation ID) and
  `CorrelationIdFilter` (takes or creates the ID, replaces unsafe values, echoes it; uses the
  `traceparent` trace ID for log lines when no tracer set `traceId`).

### Added (smss-chassis#10, D-04 exception events, §18.3 out-of-order rule, OI-17)
- `ExceptionPublisher` is implemented (was UNIMPLEMENTED, now STABLE): `ExceptionPublisher.outbox(dataSource,
  outboxPublisher, sourceService, clock)`. `raise(RaisedException)` writes exception.Raised to the outbox in
  the caller's transaction and returns a UUID v7 exception_id; `resolve(exceptionId, resolution, resolvedBy)`
  writes exception.Resolved (type, source service and record repeated from the raise). Aggregate type
  `exception`, aggregate_id = exception_id. Resolving an exception the service did not raise for the
  current MFI: `IllegalArgumentException`; resolving twice: `IllegalStateException`; an SLA with a
  fraction of a second: `IllegalArgumentException` (the schema's ISO-8601 duration has whole seconds).
- `ExceptionTables.migrationSql(schema)`: Flyway SQL for `raised_exception` (exceptions the service
  raised, resolution time, last exceptions-recon status), tenant-scoped with forced RLS.
- `ExceptionStatusHandler` + `ExceptionStatusChange`: `handle(envelope, onChange)` inside the inbox
  handler consumes exceptions.StatusChanged for the service's own exceptions (others return `false`),
  keeps the newest status and calls back. Reads only `exception_id` and `status` until exceptions-recon
  publishes the event schema (contracts/CHANGE-REQUESTS.md #4).
- `OrderedInbox` (§18.3 ordering, OI-17): `OrderedInbox.jdbc(dataSource, transactionManager, clock,
  exceptions, policy)`. `handleInOrder(consumer, envelope, handler)` processes each aggregate's events in
  aggregate_seq order: an event ahead of a gap is recorded in the inbox and held (`PARKED`, the caller
  still answers 2xx, other aggregates go on); the event that fills the gap processes the held ones in
  order in its transaction. `escalateExpiredGaps()` raises exception.Raised `EVENT_SEQUENCE_GAP` once per
  held event older than the gap timeout; a later fill processes it and resolves that exception. A new
  event with an already processed aggregate_seq is `STALE` (exception `EVENT_SEQUENCE_STALE`).
- `GapPolicy`: gap timeout (`DEFAULT_GAP_TIMEOUT` 5 minutes [Default]) and the gap exceptions' severity,
  owner role and SLA. `InboxGapEscalationJob`: `@Scheduled` on `smss.inbox.gap.cron` (default every
  minute), runs without tenant.
- `InboxTables.orderingMigrationSql(schema)`: `inbox_aggregate_seq` and `inbox_parked`, tenant-scoped,
  plus the gap-sweep read policy (no tenant, `app.inbox_gap_before`, held rows before it only).
- `EventsEndpoint(OrderedInbox, consumer[, relayClientId])`: `POST /events` with ordering.

### Changed
- `Money.parse` (and so the `SmssJsonModule` money deserializer) accepts only a strict plain decimal
  `-?\d{1,16}(\.\d{1,2})?`, at most 20 characters, checked before any `BigDecimal` is built.
  Exponents ("1e9"), "+", whitespace, grouping, ".5"/"5." and non-ASCII digits throw
  `NumberFormatException` (JSON: the existing invalid-money error); more than two decimals or 16
  integer digits throw `ArithmeticException`. Blocks BigDecimal exponent amplification (security review).
- `Money.of(BigDecimal[, RoundingMode])`, `multiply` (factor) and `divide` (divisor) refuse, before any
  scaling, an operand with more than 16 integer digits or more than 32 decimals (`ArithmeticException`;
  e.g. `1E-999999999`, `1E+999999999`). Overflow messages report precision and scale, never the digits.

### Upgrade notes
- Workflows (#16): add `implementation("io.temporal:temporal-sdk:1.41.1")` (the chassis has it
  `compileOnly`). Build the client and worker factory with `SmssTemporal.client(...)` /
  `SmssTemporal.workerFactory(client)` (or add `tenantClientInterceptor()` / `tenantWorkerInterceptor()` to
  your own options); start the factory on `ApplicationReadyEvent`, shut it down on context close. Name
  queues with `TaskQueues.name("<package>", "<purpose>")`, IDs with `WorkflowIds.forCurrentTenant(...)`,
  start with `WorkflowStarter.startOnce`. Use `WorkflowConventions.activityOptions()` in every workflow.
  Each activity calls a `@Transactional` service method that wraps its entity and outbox writes in
  `ActivityIdempotency.runOnce(ActivityIdempotency.currentKey(), ...)`; the store needs
  `IdempotencyTables.migrationSql` (#06). Unit-test workflows with `TemporalTestKit` from the test fixtures.
- Field encryption (#13): replace `FieldProtector.unimplemented()` with
  `FieldProtector.vault(URI.create(${VAULT_ADDR}), Path.of(${VAULT_TOKEN_FILE}))` (Compose sets
  `/run/smss-vault/token`; services no longer get `VAULT_TOKEN`, CHANGE-REQUESTS #11). Add `ProtectedColumns.migrationSql("<schema>", "<table>", "nida")` (and
  `phone`, `date_of_birth`) after `rlsMigrationSql` in Flyway; never keep a plaintext column. Store
  the three parts of `protect(...)`; search with `WHERE nida_hash = :searchHash`. After an operator
  rotates `smss-field-encryption`, run `ProtectedFieldRewrapper.rewrap(...)` per MFI (for example a
  scheduled job). The search key `smss-field-search` is not rotated (that would need re-hashing
  from plaintext). Uses RestClient and Jackson from the service's classpath.
- Money in entities: create the column as `NUMERIC(18,2)` in Flyway, annotate the attribute
  `@Column(precision = 18, scale = 2)`, and make `MoneyConverter` visible to the persistence unit
  (add `com.smss.chassis.money` to `@EntityScan` or list the class); it applies itself to every Money.
  The chassis takes `jakarta.persistence` from the service's classpath (data-jpa).
- Callers that fed `Money.parse` exponent or "+"-signed text must send a plain decimal instead.
- Add `OutboxTables.migrationSql("<schema>")` to a Flyway migration; drop any own outbox table.
- Replace `OutboxPublisher.unimplemented()` with `OutboxPublisher.jdbc(dataSource, "<package>",
  clock, objectMapper, correlationIdSupplier)` on the same tenant-scoped `DataSource` your
  transaction manager uses, and call it in the `@Transactional` method that saves the entity.
- Build messages with the constructor without `aggregateSeq`; a non-zero `aggregateSeq` is refused.
- Before the first Flyway migration, have the platform run `MaintenanceRole.provisioningSql("<role>")`
  as a superuser in the shared database and in every level-3 MFI database (the outbox, idempotency and
  ordering migrations fail without it); the RLS harness does this in `createServiceSchema` /
  `createDedicatedDatabase`. A service whose directory places MFIs at level 2 or 3 overrides
  `TenantDirectory.placements()` so the jobs visit those schemas and databases.
- Register `new OutboxRetentionJob(dataSource, clock, retention, batchSize)` as a bean and enable
  scheduling. Retention is age-based: keep it longer than cdc-relay's whole delivery and retry window.
- The publisher uses spring-jdbc from the service's classpath (`compileOnly` in the chassis).
- Consumers: add `InboxTables.migrationSql("<schema>")` to a Flyway migration and drop any own inbox
  table. Replace `InboxGuard.unimplemented()` with `InboxGuard.jdbc(dataSource, transactionManager,
  clock)` on the tenant-scoped `DataSource` and the transaction manager over it. Expose
  `@PostMapping("/events") ResponseEntity<Void> events(@RequestBody JsonNode body)` returning
  `new EventsEndpoint(guard, "<package>").receive(caller, body, handler)`, with the caller from the
  verified JWT (smss-chassis#08). Do not annotate the controller or the call `@Transactional`; the
  handler's `@Transactional` service methods join the inbox transaction.
- The test-fixtures variant now brings `com.networknt:json-schema-validator`; put your
  `contracts/` on the test classpath under `contracts/` to validate payloads.
- Service-to-service auth (#08): add `spring-boot-starter-oauth2-resource-server` (Spring Security 7
  is `compileOnly` in the chassis). Declare `JwtDecoder` with `ServiceSecurity.jwtDecoder(
  ${KEYCLOAK_ISSUER_URI}, ${KEYCLOAK_JWK_SET_URI}, ServiceSecurity.DEFAULT_AUDIENCE)` and
  `SecurityFilterChain` with `ServiceSecurity.apply(http, decoder).build()`; read the caller with
  `CallerIdentities.require()`. For outbound calls build `ServiceTokenProvider.clientCredentials(
  oauth2.token-uri, oauth2.client-id, oauth2.client-secret)` from Vault `secret/smss/<service>` and
  `ServiceRestClients.configure(restClientBuilder.clone(), tokens)`. Set
  `logging.pattern.correlation=` `CorrelationId.LOG_PATTERN` so log lines carry trace and correlation IDs.
- Replace any `ServiceTokenProvider.unimplemented()` bean with `clientCredentials(...)`.
- Register `IdempotencyFilter` (#06) behind the tenant filter of #08:
  `ServiceSecurity.apply(http, decoder).addFilterAfter(idempotencyFilter, CallerContextFilter.class)`.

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

### Added (smss-chassis#03)
- §18.1 API conventions:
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

### Upgrade notes
- Replace your `DataSource` bean with `TenantDataSource.wrap(pool)` (or the directory overload once
  your service binds a `TenantDirectory` to institution-iam); JPA and JdbcTemplate both use it.
- Make every MFI table tenant-scoped in Flyway with `rlsMigrationSql`, list platform-wide tables in
  `META-INF/smss/global-tables`, and add a test that runs `RlsTestHarness.assertSchemaCompliant`
  after your migrations plus `assertIsolated` per table.
- Policies created with the 0.1.0 SRS wording `current_setting('app.mfi_id')::uuid` fail with a cast
  error when no tenant is set; recreate them with `rlsMigrationSql`.
- Add `@RestControllerAdvice public class ApiExceptionHandler extends ProblemAdvice {}` and
  `@Bean SmssJsonModule smssJsonModule()` to the service. Remove any own problem+json handler.
- The new types use Spring MVC, spring-tx, jakarta.validation, the servlet API and Jackson 3 from the
  service's classpath (`compileOnly` in the chassis; the POM declares no runtime dependencies).

## [0.1.0] - 2026-12-05

### Added
- First published artifact `com.smss:smss-chassis:0.1.0` with the full public API surface; list,
  entry points and stability in `libs/smss-chassis/contracts/public-api.md`.
- Implemented: `TenantContext`, `EventEnvelope` (§18.3 wire names), `OutboxMessage`, `Money`
  (no double/float, explicit rounding), `SmssClock` (`system()`, `fixed()`), `Problem` and
  `ProblemCodes`, `ApiProblemException`, data-protection and exception value types, `ChassisInfo`.
- Unimplemented with fixed signatures (every call throws `NotYetImplementedException`):
  `TenantDataSource` (#02), `OutboxPublisher` (#04), `InboxGuard` (#05), `IdempotencyStore` (#06),
  `ServiceTokenProvider` (#08), `AuditWriter` (#09), `ExceptionPublisher` (#10), `UsageMeter` (#12),
  `FieldProtector` (#13), `Masker` (#14).
- Contract registry skeleton `libs/smss-chassis/contracts/` with JSON Schemas for the §18.3 envelope,
  `exception.Raised`, `exception.Resolved` and `platform.UsageReported` (CC-001).

### Upgrade notes
- First version: add `smss-chassis = "0.1.0"` to your `services/<name>/gradle/smss.versions.toml`
  and depend on `smss<Name>.smss.chassis`. No runtime dependencies are pulled in.
- Code against the interfaces now; register `X.unimplemented()` placeholders where you need a bean.
  They throw at call time, so a service never runs believing an unimplemented capability worked.
  Replace them when the delivering ticket's version ships (see the table in public-api.md).
