# AGENTS.md – smss-chassis

You are the coding agent for the **smss-chassis** work package of SMSS (Library). Other agents are building the other 23 packages in parallel. Stay inside your scope so nobody's work collides.

## Read in this order
1. `../../SHARED-CORE.md` – binding principles, tenancy, conventions, NFRs, event catalogue. Everything in it applies to you.
2. `../../DECISIONS.md` – binding decisions that override or complete the SRS. Where they differ, the decision wins.
3. `CONTRACTS.md` – what you provide, publish, consume and call (including decision additions at the end).
4. `SPEC.md` – your requirements, verbatim from the SRS.
5. `../../README.md` – the package map, repository layout and build order.

## Scope
Versioned chassis libraries each service pins by version (D-16): tenant context + RLS, outbox/inbox, idempotency, problem+json, Money, clock, field encryption/masking, event envelope, audit outbox, exception events, usage reporting, service-to-service JWT.

**Requirements you own (4):** FR-SHR-090–092, SIM-007

## Where you work
- Code: `libs/smss-chassis/` in the Gradle (Kotlin DSL) repository (D-15). Do not edit other packages' directories.
- Publish versioned artifacts to the Compose Maven repository; consumers pin your version (D-16/D-17).
- Contracts you own: `libs/smss-chassis/contracts/` (OpenAPI, event JSON Schemas). Publish these **first**, before implementation, so consumers can start.
- Contracts you consume: read-only. Every gap found at split time is already closed in DECISIONS.md. If something is still missing or wrong, write a change request in `../../contracts/CHANGE-REQUESTS.md` naming the owner; do not work around it.

## Code structure (D-27 to D-32)

Services use a traditional layered structure with Spring Data JPA, JdbcTemplate for batches, Java records + MapStruct and no Lombok. The chassis must therefore provide: a tenant-aware `DataSource`/connection customiser that sets `app.mfi_id` for both JPA and JdbcTemplate; a JPA `OutboxEvent`/`InboxEvent` entity + repository and an `OutboxPublisher` to call inside `@Transactional` service methods; an inbox-checking helper for `POST /events` controllers; the audit-outbox writer; a `@RestControllerAdvice` base for problem+json; idempotency filter; client-credentials `RestClient` builder. No ArchUnit rule set: layer and money rules are checked in code review (D-32).

## Out of scope – do not implement
- Anything owned by another package: platform-compose, cdc-relay, smss-loan-math, institution-iam, rule-engine, customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, sector-reports, payment-tracker, integration-hub, provider-sim, notifications, documents, audit, exceptions-recon, web-workspace, dfa-mobile, migration-service, qa-e2e.
- Writing to any schema other than your own (principle 1, §2.4). Other services' data reaches you only through their APIs or events.
- Live provider connections (§2.3): all outside parties are simulators behind integration-hub.
- Kubernetes, Helm, Argo CD, Istio, HA/DR clustering (D-14).

## Working before your dependencies exist
- Code against the published contracts; use contract stubs (consumer-driven contract tests) for services that are not ready.
- Use smss-chassis and smss-loan-math snapshots as soon as they publish; until then, depend on their published interfaces only.
- For anything external, go through integration-hub ports; in tests use provider-sim scenario triggers (§19.4).

## Notes for this package
- Implements, as reusable code, the binding conventions in 00-common: §5.2 FR-PLT-010–012 (tenant context resolver, `SET app.mfi_id`, RLS base migration helpers), §17.1 table conventions + outbox/inbox tables, §18.1 API conventions (Idempotency-Key store, RFC 9457 errors, cursor pagination, If-Match), §18.3 event envelope, §21.4 standards as amended by D-27–D-32 (Money type, tenant-aware DataSource for JPA and JdbcTemplate, RLS test harness; layer and double/float rules are checked in code review, not by ArchUnit (D-32)).
- Owns the clock abstraction of SIM-007 (every service reads time through it). The `/sim/v1/clock/advance` endpoint itself belongs to provider-sim.
- Hosts the contract registry skeleton (`contracts/` layout, OpenAPI and JSON Schema lint in CI).
- Publish a first usable version early: every Wave 1 and Wave 2 agent depends on it.

- **D-16:** Publish as versioned artifacts (`com.smss.chassis:*`) to the Compose Maven repository; services consume by version, never as a project dependency.
- Also owns: the audit-outbox library (D-03), the `exception.Raised/Resolved` event types and publisher (D-04), `platform.UsageReported` publisher (D-23), service-to-service client-credentials JWT support (D-14).
- Decisions that affect you: D-03, D-04, D-16, D-23, D-28 (see DECISIONS.md).

## Open items and legal questions touching this package
OI-06 – see 00-common §25. Build every **[Default]** value as a configurable parameter so a later decision changes data, not code.

## Definition of done
- Every requirement above has its acceptance criteria passing in an automated test (or a documented manual test where automation is impossible), §1.2.
- Contracts published and contract tests green against every consumer/provider listed in CONTRACTS.md.
- Every table: `mfi_id NOT NULL`, RLS policy with `FORCE ROW LEVEL SECURITY`, covered by an RLS test (FR-PLT-011, §21.4); component tests on real PostgreSQL with RLS on.
- State changes and outbox row in one transaction; consumers idempotent via inbox (NFR-ARC-001, §17.1).
- Coverage: ≥ 90 % lines on the `service` package; calculation code 100 % branches with golden vectors (§21.4 as amended by D-32).
- Health, readiness and metrics endpoints; OpenTelemetry trace ID on every log line (NFR-OPS-001, §21.2).
- Passes the cross-MFI isolation suite for every endpoint it exposes (§24.3).
