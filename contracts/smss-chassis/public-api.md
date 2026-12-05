# smss-chassis public API (0.1.0)

smss-chassis has no HTTP API. Its contract is (1) the public Java API of the artifact
`com.smss:smss-chassis` and (2) the event JSON Schemas in `events/`. Services consume it by
coordinates and a pinned version from their own catalog (`services/<name>/gradle/smss.versions.toml`,
template `gradle/templates/service.versions.toml`), never as `project(":libs:smss-chassis")` (D-16).

- Signature baseline: `public-api.txt` (generated, checked by `ApiCompatibilityTest`).
- Changes and upgrade notes: `libs/smss-chassis/CHANGELOG.md`.
- Coordinates: D-16 names the chassis `com.smss.chassis:*`; the repository resolves group `com.smss`
  only (root `settings.gradle.kts`, owned by platform-compose), so 0.1.0 ships as one artifact,
  `com.smss:smss-chassis`. Splitting it into several artifacts later is a MAJOR change.
- 0.1.0 has no runtime dependencies (JDK only). Spring wiring (filters, `@RestControllerAdvice` base,
  JPA entities, auto-configuration) arrives additively with the tickets named below.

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
| tenant context | `com.smss.chassis.tenant.TenantDataSource` | UNIMPLEMENTED | smss-chassis#02 | `wrap(DataSource)` sets `app.mfi_id` on every JPA/JdbcTemplate connection; `rlsMigrationSql(schema, table)` for Flyway. FR-PLT-010–012. |
| outbox | `com.smss.chassis.outbox.OutboxPublisher` | UNIMPLEMENTED | smss-chassis#04 | `publish(OutboxMessage)` in the caller's `@Transactional` method (D-30). |
| outbox | `com.smss.chassis.outbox.OutboxMessage` | STABLE | smss-chassis#01 | Input to the publisher; §17.1 outbox columns. |
| inbox | `com.smss.chassis.inbox.InboxGuard` | UNIMPLEMENTED | smss-chassis#05 | `handleOnce(consumer, envelope, handler)` for `POST /events`. |
| idempotency | `com.smss.chassis.idempotency.IdempotencyStore` | UNIMPLEMENTED | smss-chassis#06 | `Idempotency-Key` store, 7-day default retention (configurable), IDEMPOTENCY_CONFLICT. |
| idempotency | `com.smss.chassis.idempotency.StoredResponse` | STABLE | smss-chassis#01 | Replayed status, content type, body. |
| problem+json | `com.smss.chassis.problem.Problem` | INCUBATING | smss-chassis#03 | RFC 9457 body with stable `code`, rule key + version. |
| problem+json | `com.smss.chassis.problem.ProblemCodes` | INCUBATING | smss-chassis#03 | Cross-service codes; more are added by #03, #17. |
| problem+json | `com.smss.chassis.problem.ApiProblemException` | INCUBATING | smss-chassis#03 | Throw from a `@Service`; the advice base (#03) renders it. |
| money | `com.smss.chassis.money.Money` | INCUBATING | smss-chassis#07 | TZS, scale 2, no double/float, explicit `RoundingMode`. JPA NUMERIC(18,2) mapping and JSON string format added by #07. |
| clock | `com.smss.chassis.clock.SmssClock` | INCUBATING | smss-chassis#11 | `now()`, `today()` (EAT), `system()`, `fixed(...)`. Simulated time (SIM-007) added by #11. |
| event envelope | `com.smss.chassis.event.EventEnvelope` | STABLE | smss-chassis#01 | §18.3 envelope, SRS wire names (`WIRE_FIELDS`, `toWireMap()`); schema `events/EventEnvelope.json`. |
| event envelope | `com.smss.chassis.event.EventTypes` | STABLE | smss-chassis#01 | Event types owned by the chassis. |
| field encryption | `com.smss.chassis.dataprotection.FieldProtector` | UNIMPLEMENTED | smss-chassis#13 | `protect`, `reveal`, `searchHash` (FR-SHR-090). |
| field encryption | `com.smss.chassis.dataprotection.ProtectedField` | STABLE | smss-chassis#01 | NIDA_NUMBER, PHONE, DATE_OF_BIRTH. |
| field encryption | `com.smss.chassis.dataprotection.ProtectedValue` | STABLE | smss-chassis#01 | Ciphertext, keyed hash, key version. |
| masking | `com.smss.chassis.dataprotection.Masker` | UNIMPLEMENTED | smss-chassis#14 | `apply(kind, value, viewer)` (FR-SHR-091). |
| masking | `com.smss.chassis.dataprotection.PersonalDataKind` | INCUBATING | smss-chassis#14 | Kinds of personal data. |
| masking | `com.smss.chassis.dataprotection.Viewer` | INCUBATING | smss-chassis#14 | Caller roles and own-portfolio flag. |
| audit outbox | `com.smss.chassis.audit.AuditWriter` | UNIMPLEMENTED | smss-chassis#09 | `record(AuditEntry)` into `audit_outbox` in the caller's transaction (D-03). |
| audit outbox | `com.smss.chassis.audit.AuditEntry` | INCUBATING | smss-chassis#09 | Follows audit's record schema once audit#01 publishes it. |
| exception events | `com.smss.chassis.exceptions.ExceptionPublisher` | UNIMPLEMENTED | smss-chassis#10 | `raise`, `resolve`; schemas `events/ExceptionRaised.json`, `events/ExceptionResolved.json` (D-04). |
| exception events | `com.smss.chassis.exceptions.RaisedException` | STABLE | smss-chassis#01 | exception.Raised payload fields. |
| exception events | `com.smss.chassis.exceptions.ExceptionSeverity` | STABLE | smss-chassis#01 | critical, financial, operational (FR-SHR-080). |
| usage reporting | `com.smss.chassis.usage.UsageMeter` | UNIMPLEMENTED | smss-chassis#12 | `count(meter, quantity[, tariffProfile])`; daily `platform.UsageReported`, schema `events/UsageReported.json` (D-23). |
| service-to-service auth | `com.smss.chassis.auth.ServiceTokenProvider` | UNIMPLEMENTED | smss-chassis#08 | Client-credentials access token (D-14). |
| service-to-service auth | `com.smss.chassis.auth.CallerIdentity` | INCUBATING | smss-chassis#08 | Verified inbound caller: subject, client, roles, tenant. |
| library | `com.smss.chassis.ChassisInfo` | STABLE | smss-chassis#01 | `version()` of the jar on the classpath. |
| library | `com.smss.chassis.Api` | STABLE | smss-chassis#01 | Stability annotation on every public type. |
| library | `com.smss.chassis.Stability` | STABLE | smss-chassis#01 | The levels above. |
| library | `com.smss.chassis.NotYetImplementedException` | STABLE | smss-chassis#01 | Thrown by UNIMPLEMENTED entry points; `capability()`, `ticket()`. |

`com.smss.chassis.internal` is not API and may change in any version.

## Events (JSON Schema 2020-12, `events/`)

| Event | Schema | Version | Decision |
|---|---|---|---|
| §18.3 envelope (every event) | `events/EventEnvelope.json` | 1 | D-30 |
| exception.Raised | `events/ExceptionRaised.json` | 1 | D-04 |
| exception.Resolved | `events/ExceptionResolved.json` | 1 | D-04 |
| platform.UsageReported | `events/UsageReported.json` | 1 | D-23 |

Schema `$id`s use the prefix `https://smss.local/contracts/<owner>/`; it is an identifier only and
is never fetched (INT-005). Event schemas reference the envelope with a relative `$ref`.
