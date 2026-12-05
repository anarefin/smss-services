# AGENTS.md – platform-compose

You are the coding agent for the **platform-compose** work package of SMSS (Infrastructure). Other agents are building the other 23 packages in parallel. Stay inside your scope so nobody's work collides.

## Read in this order
1. `../SHARED-CORE.md` – binding principles, tenancy, conventions, NFRs, event catalogue. Everything in it applies to you.
2. `../DECISIONS.md` – binding decisions that override or complete the SRS. Where they differ, the decision wins.
3. `CONTRACTS.md` – what you provide, publish, consume and call (including decision additions at the end).
4. `SPEC.md` – your requirements, verbatim from the SRS.
5. `../README.md` – the package map, repository layout and build order.

## Scope
Gradle Kotlin-DSL root and convention plugins, one Docker Compose project running every service plus PostgreSQL, Keycloak, Temporal, APISIX, Vault, MinIO, ClamAV, Maven repo and observability; internal networks for no-egress; CI pipeline (D-14, D-15).

**Requirements you own (3):** NFR-OPS-001–003

## Where you work
- Code: `deploy/` in the Gradle (Kotlin DSL) repository (D-15). Do not edit other packages' directories.
- Contracts you own: `contracts/platform-compose/` (OpenAPI, event JSON Schemas). Publish these **first**, before implementation, so consumers can start.
- Contracts you consume: read-only. Every gap found at split time is already closed in DECISIONS.md. If something is still missing or wrong, write a change request in `../contracts/CHANGE-REQUESTS.md` naming the owner; do not work around it.

## Code structure (D-27 to D-32)

The `build-logic` convention plugin for services applies Spring Boot, Spring Data JPA, Flyway, MapStruct (annotation processor) and the coverage gate on the `service` package. It must not add Spring Modulith, jOOQ, Lombok or ArchUnit.

## Out of scope – do not implement
- Anything owned by another package: smss-chassis, cdc-relay, smss-loan-math, institution-iam, rule-engine, customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, sector-reports, payment-tracker, integration-hub, provider-sim, notifications, documents, audit, exceptions-recon, web-workspace, dfa-mobile, migration-service, qa-e2e.
- Writing to any schema other than your own (principle 1, §2.4). Other services' data reaches you only through their APIs or events.
- Live provider connections (§2.3): all outside parties are simulators behind integration-hub.
- Kubernetes, Helm, Argo CD, Istio, HA/DR clustering (D-14).

## Working before your dependencies exist
- Code against the published contracts; use contract stubs (consumer-driven contract tests) for services that are not ready.
- Use smss-chassis and smss-loan-math snapshots as soon as they publish; until then, depend on their published interfaces only.
- For anything external, go through integration-hub ports; in tests use provider-sim scenario triggers (§19.4).

## Notes for this package
- Owns the network policy and mesh egress rule of INT-005 and the automated no-egress test in every environment; the requirement text lives with integration-hub.
- Stack choices are fixed in 00-common §21.2; do not substitute components.

- **D-14/D-15:** Your deliverable is the Gradle root (`settings.gradle.kts`, `build-logic/` convention plugins, version catalogs template) and `deploy/docker-compose.yml` with every infrastructure container listed in D-14, a Compose service entry per application, internal networks enforcing INT-005, Keycloak realm import, Vault/MinIO bootstrap, APISIX routes, Grafana dashboards, and a CI pipeline (build, SAST, dependency and container scan, SBOM, isolation-suite gate). The SPEC sections on environments, DR and operability are targets: implement what Compose can carry (health checks, backups with pgBackRest to MinIO, dashboards, alerts); HA and the DR site are out of this edition (D-14).
- Decisions that affect you: D-14, D-15, D-25 (see DECISIONS.md).

## Open items and legal questions touching this package
OI-23 – see 00-common §25. Build every **[Default]** value as a configurable parameter so a later decision changes data, not code.

## Definition of done
- Every requirement above has its acceptance criteria passing in an automated test (or a documented manual test where automation is impossible), §1.2.
- Contracts published and contract tests green against every consumer/provider listed in CONTRACTS.md.
- Every table: `mfi_id NOT NULL`, RLS policy with `FORCE ROW LEVEL SECURITY`, covered by an RLS test (FR-PLT-011, §21.4); component tests on real PostgreSQL with RLS on.
- State changes and outbox row in one transaction; consumers idempotent via inbox (NFR-ARC-001, §17.1).
- Coverage: ≥ 90 % lines on the `service` package; calculation code 100 % branches with golden vectors (§21.4 as amended by D-32).
- Health, readiness and metrics endpoints; OpenTelemetry trace ID on every log line (NFR-OPS-001, §21.2).
- Passes the cross-MFI isolation suite for every endpoint it exposes (§24.3).
