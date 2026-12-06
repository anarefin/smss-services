# AGENTS.md – collections

You are the coding agent for the **collections** work package of SMSS (Business service). Other agents are building the other 23 packages in parallel. Stay inside your scope so nobody's work collides.

## Read in this order
1. `../../SHARED-CORE.md` – binding principles, tenancy, conventions, NFRs, event catalogue. Everything in it applies to you.
2. `../../DECISIONS.md` – binding decisions that override or complete the SRS. Where they differ, the decision wins.
3. `CONTRACTS.md` – what you provide, publish, consume and call (including decision additions at the end).
4. `SPEC.md` – your requirements, verbatim from the SRS.
5. `../../README.md` – the package map, repository layout and build order.

## Scope
Due lists, centre meetings, receipt channels (cash, mobile money, bank), cash custody and hand-over, follow-up, formal recovery; plus the dfa-sync server feature (sync protocol, receipt integrity, conflicts, lost devices).

**Requirements you own (38):** FR-COL-001–003, FR-COL-010–016, FR-COL-020–024, FR-COL-030–034, FR-COL-040–044, FR-DFA-020–024, FR-DFA-030–033, FR-DFA-040–043

## Where you work
- Code: `services/collections/` in the Gradle (Kotlin DSL) repository (D-15). Do not edit other packages' directories.
- Standalone: your own Spring Boot application, Dockerfile and Docker Compose service; depend on smss-chassis and smss-loan-math **by published version** only, never as a project dependency (D-16, D-17). You must be able to build, start and redeploy alone.
- Contracts you own: `services/collections/contracts/` (OpenAPI, event JSON Schemas). Publish these **first**, before implementation, so consumers can start.
- Contracts you consume: read-only. Every gap found at split time is already closed in DECISIONS.md. If something is still missing or wrong, write a change request in `../../contracts/CHANGE-REQUESTS.md` naming the owner; do not work around it.

## Code structure (D-27 to D-32)

One Spring Boot application, one schema `collections`, traditional layered structure:

```
services/collections/
├── build.gradle.kts            pins smss-chassis / smss-loan-math by version (D-16, D-17)
├── Dockerfile
└── src/main/java/com/smss/collections/
    ├── CollectionsApplication.java
    ├── controller/   @RestController – Bean Validation, delegate to services, no logic; EventInboxController (POST /events)
    ├── service/      @Service + @Transactional – all business rules, §16 state transitions, rule-engine calls, outbox writes
    ├── repository/   Spring Data JpaRepository interfaces; native-SQL/JdbcTemplate DAOs for batch paths (D-28)
    ├── entity/       JPA @Entity classes, hand-written, no business methods, BigDecimal money (D-31)
    ├── dto/          Java records for requests, responses and event payloads
    ├── mapper/       MapStruct mappers entity <-> dto
    ├── event/        outbox publisher helpers and event handlers called by the inbox controller (D-30)
    ├── client/       REST clients to other services (client-credentials JWT) and integration-hub ports
    ├── workflow/     Temporal workflows and activities calling @Service classes (D-32)
    ├── scheduler/    @Scheduled jobs (EOD, month-end, reminders) calling @Service classes
    ├── config/       Spring configuration (security, Temporal, JPA, chassis wiring)
    └── exception/    exceptions + @RestControllerAdvice producing RFC 9457 problem+json
src/main/resources/db/migration/   Flyway migrations for schema `collections` only (D-29), each table with mfi_id + RLS
```

Rules (D-27 to D-32): no DDD (no aggregates, domain/application/infrastructure layers), no CQRS, no Spring Modulith, no hexagonal ports/adapters inside the service, no Lombok. Controllers → services → repositories only, and no double/float in entity, dto or service code; checked in code review (no ArchUnit, D-32). Entities never leave the service layer. The outbox row is saved in the same `@Transactional` service method as the entity; Debezium CDC (cdc-relay) publishes it (D-30).

## Out of scope – do not implement
- Anything owned by another package: platform-compose, smss-chassis, cdc-relay, smss-loan-math, institution-iam, rule-engine, customer-origination, loan-servicing, finance, compliance-reporting, aml, sector-reports, payment-tracker, integration-hub, provider-sim, notifications, documents, audit, exceptions-recon, web-workspace, dfa-mobile, migration-service, qa-e2e.
- Writing to any schema other than your own (principle 1, §2.4). Other services' data reaches you only through their APIs or events.
- Live provider connections (§2.3): all outside parties are simulators behind integration-hub.
- Kubernetes, Helm, Argo CD, Istio, HA/DR clustering (D-14).

## Working before your dependencies exist
- Code against the published contracts; use contract stubs (consumer-driven contract tests) for services that are not ready.
- Use smss-chassis and smss-loan-math snapshots as soon as they publish; until then, depend on their published interfaces only.
- For anything external, go through integration-hub ports; in tests use provider-sim scenario triggers (§19.4).

## Notes for this package
- Includes the dfa-sync feature as ordinary layered classes (`DfaSyncController`, `DfaSyncService`; server side of the DFA sync protocol, §14.5–14.8). The client side is dfa-mobile; agree the sync payload schemas with that agent first.
- Keeps local device tables (public key, cursors, receipt sequence) fed by institution-iam device events (D-11).

- Decisions that affect you: D-01, D-02, D-03, D-04, D-05, D-07, D-08, D-10, D-11, D-12, D-14, D-16, D-20, D-21, D-22, D-23, D-29 (see DECISIONS.md).

## Open items and legal questions touching this package
LC-05 – see 00-common §25. Build every **[Default]** value as a configurable parameter so a later decision changes data, not code.

## Definition of done
- Every requirement above has its acceptance criteria passing in an automated test (or a documented manual test where automation is impossible), §1.2.
- Contracts published and contract tests green against every consumer/provider listed in CONTRACTS.md.
- Every table: `mfi_id NOT NULL`, RLS policy with `FORCE ROW LEVEL SECURITY`, covered by an RLS test (FR-PLT-011, §21.4); component tests on real PostgreSQL with RLS on.
- State changes and outbox row in one transaction; consumers idempotent via inbox (NFR-ARC-001, §17.1).
- Coverage: ≥ 90 % lines on the `service` package; calculation code 100 % branches with golden vectors (§21.4 as amended by D-32).
- Health, readiness and metrics endpoints; OpenTelemetry trace ID on every log line (NFR-OPS-001, §21.2).
- Passes the cross-MFI isolation suite for every endpoint it exposes (§24.3).
- Own Dockerfile and Compose service with health check; starts with only infrastructure containers plus contract stubs (D-14).
- Writes audit records via audit_outbox, raises exceptions via `exception.Raised`, publishes `platform.UsageReported` and `reporting-view.yaml` (D-03, D-04, D-09, D-23).
- Service-to-service calls authenticated with Keycloak client-credentials JWT (D-14).
