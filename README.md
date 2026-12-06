# SMSS SRS – work packages for parallel coding agents

Split of the **SMSS SRS v1.0-mock (Simulated Integrations Edition)** (26 sections, ~28,000 words) into 24 work packages, one per service or deployable from SRS §21.1, plus the libraries, infrastructure, tooling and acceptance suite the SRS requires but does not list as services.

## How to use this
1. This folder is the skeleton of the GitLab monorepo (D-33). Developers start Claude Code in a package directory; see `CLAUDE-CODE-TEAM-GUIDE.md`.
2. Each session loads the root `CLAUDE.md` and the package `CLAUDE.md` (which imports `AGENTS.md`), then reads `SHARED-CORE.md`, `DECISIONS.md`, `CONTRACTS.md` and `SPEC.md` as needed.
3. **First task for every agent:** publish its own contracts (OpenAPI + event JSON Schemas + reporting view) under `<pkg-dir>/contracts/`, including the additions in `DECISIONS.md`.
4. Contracts are the gate. A service can't start its skeleton (ticket `#02`) until its own `#01` contract and the contracts its tickets depend on have merged to `main`. After that, packages build in parallel against contracts and stubs. The waves below show when real integration becomes possible; the current next steps are under [Status and next steps](#status-and-next-steps-as-of-2026-12-06).

## Folder layout
```
CLAUDE.md                       root instructions every Claude Code session loads
CLAUDE-CODE-TEAM-GUIDE.md       how the team works with Claude Code (worktrees, MRs, review)
SHARED-CORE.md                  binding for everyone (principles, tenancy, conventions, NFRs, events, open items)
DECISIONS.md                    D-01–D-34: every gap closed; overrides the SRS where they differ
contracts/CONTRACTS-INDEX.md    all key APIs, the full event catalogue, hub ports, simulator API
contracts/CHANGE-REQUESTS.md    contract change requests between packages
<package dir>/CLAUDE.md         package instructions for Claude Code (imports AGENTS.md)
<package dir>/AGENTS.md         scope, boundaries, dependencies, code structure, definition of done
<package dir>/SPEC.md           verbatim SRS sections the package owns (original numbering)
<package dir>/CONTRACTS.md      APIs provided, events published/consumed, synchronous calls out
```

## Package map

| # | Package (directory) | Kind | Wave | Reqs owned | Scope |
|---|---|---|---|---|---|
| 01 | [platform-compose](deploy/AGENTS.md) `deploy/` | Infrastructure | 0 | 3 | Gradle Kotlin-DSL root and convention plugins, one Docker Compose project running every service plus PostgreSQL, Keycloak, Temporal, APISIX, Vault, MinIO, ClamAV, Maven repo and observability; internal networks for no-egress; CI pipeline (D-14, D-15). |
| 02 | [smss-chassis](libs/smss-chassis/AGENTS.md) `libs/smss-chassis/` | Library | 0 | 4 | Versioned chassis libraries each service pins by version (D-16): tenant context + RLS, outbox/inbox, idempotency, problem+json, Money, clock, field encryption/masking, event envelope, audit outbox, exception events, usage reporting, service-to-service JWT. |
| 03 | [cdc-relay](services/cdc-relay/AGENTS.md) `services/cdc-relay/` | Infrastructure service | 1 | 4 | Debezium embedded engine reading each database's WAL, mapping outbox inserts to events, delivering to subscriber /events endpoints with per-aggregate ordering, retries and dead-lettering. |
| 04 | [smss-loan-math](libs/smss-loan-math/AGENTS.md) `libs/smss-loan-math/` | Library | 0 | 0 | Versioned Java calculation library (schedules, accrual, back-dated recalculation, DPD, classification/provisioning, EAR, payoff, capital/liquidity) with golden test vectors; Kotlin port vectors shared with the DFA. |
| 05 | [institution-iam](services/institution-iam/AGENTS.md) `services/institution-iam/` | Platform service | 1 | 35 | MFI register, tenant directory, onboarding/tenancy-move/suspension/exit workflows, platform metering, institution profile, org tree, staff, governance, calendar, branch day, Keycloak identity, approvals/task inbox. |
| 06 | [rule-engine](services/rule-engine/AGENTS.md) `services/rule-engine/` | Platform service | 1 | 5 | Dated, versioned regulatory parameters by jurisdiction and provider type, maker-checker activation, evaluate API (p95 < 50 ms), explain API, seeded with the §4.2 Mainland rule set. |
| 07 | [customer-origination](services/customer-origination/AGENTS.md) `services/customer-origination/` | Business service | 2 | 50 | Member & Product (members, KYC, consents, groups, products, repeat eligibility) and Origination & Approval (application, appraisal, CRB enquiry, decision, approval matrix, KFS/agreement, payout release). |
| 08 | [loan-servicing](services/loan-servicing/AGENTS.md) `services/loan-servicing/` | Business service | 2 | 40 | The authoritative loan account: activation, schedules, accrual, allocation, arrears/classification, reschedule/restructure, write-off, statements, closure, collateral, customer liabilities, death events; optional loan-insurance feature (feature flag). |
| 09 | [collections](services/collections/AGENTS.md) `services/collections/` | Business service | 2 | 38 | Due lists, centre meetings, receipt channels (cash, mobile money, bank), cash custody and hand-over, follow-up, formal recovery; plus the dfa-sync server feature (sync protocol, receipt integrity, conflicts, lost devices). |
| 10 | [finance](services/finance/AGENTS.md) `services/finance/` | Business service | 2 | 23 | Chart of accounts, event-driven posting engine and posting rules, reconciliation against statements, provisioning, capital/liquidity monitoring, period close, other finance functions. |
| 11 | [compliance-reporting](services/compliance-reporting/AGENTS.md) `services/compliance-reporting/` | Business service | 2 | 63 | Regulatory profiles, return lifecycle, monthly CRB file and disputes, complaints, conduct monitoring, board/governance reporting, the CDC-fed reporting store and the report catalogue (XLSX/PDF/CSV rendering). |
| 12 | [aml](services/aml/AGENTS.md) `services/aml/` | Platform service | 2 | 5 | Customer due diligence screening against sanctions/PEP lists, risk rating, event-driven transaction monitoring, MLRO cases with tipping-off controls, STR filing to the FIU. |
| 13 | [sector-reports](services/sector-reports/AGENTS.md) `services/sector-reports/` | Platform service | 3 | 12 | Anonymised cross-MFI sector dataset (salted hashes, small-cell suppression, opt-in per indicator set) and the RPT-S01–S10 indicators for SSE/TAMFI/TAMIU/FSDT. |
| 14 | [payment-tracker](services/payment-tracker/AGENTS.md) `services/payment-tracker/` | Platform service | 1 | 4 | Every money movement with ptx_id, attempts and the three independent facts (accepted, settled, reconciled); attempt state machine; per-provider finality rules; no blind resend. |
| 15 | [integration-hub](services/integration-hub/AGENTS.md) `services/integration-hub/` | Platform service | 1 | 10 | The only component that talks to providers: 13 provider-neutral ports, simulator adapters, per-MFI binding in Vault, timeouts/retries/circuit breakers, signed callback intake, metering, SIMULATED marking, contract suites. |
| 16 | [provider-sim](services/provider-sim/AGENTS.md) `services/provider-sim/` | Platform service (test double) | 1 | 11 | Provider Simulator Suite: NIDA, CRB A/B, five mobile-money profiles, banks/TIPS, SMS, email, BoT, FIU, insurer, sanctions/PEP lists, with independent ledgers, scenario engine, determinism, console API and simulated time. |
| 17 | [notifications](services/notifications/AGENTS.md) `services/notifications/` | Platform service | 1 | 4 | Event-driven SMS (and email) with per-MFI sender ID, bilingual templates, 2-segment limit, delivery reports that gate legal notice clocks, marketing-consent filter. |
| 18 | [documents](services/documents/AGENTS.md) `services/documents/` | Platform service | 1 | 3 | S3-compatible document store with per-MFI keys, metadata, virus scanning, image compression, and versioned bilingual PDF/A template rendering (KFS, agreement, notices, statements, certificates). |
| 19 | [audit](services/audit/AGENTS.md) `services/audit/` | Platform service | 1 | 3 | Append-only, daily hash-chained audit log with WORM root hashes; search and export for internal auditors and BoT examiners. |
| 20 | [exceptions-recon](services/exceptions-recon/AGENTS.md) `services/exceptions-recon/` | Platform service | 1 | 2 | One exception model across services with severity, owner, ageing and SLA; dead-lettered events land here; critical paging; close blockers. |
| 21 | [web-workspace](apps/web-workspace/AGENTS.md) `apps/web-workspace/` | Channel (BFF + SPA) | 2 | 0 | React + TypeScript SPA with Spring Boot BFF: branch workspace for every staff role, admin console (SSE), simulator console UI, sector portal, task inbox; bilingual, WCAG 2.2 AA, 1 Mbps-friendly. |
| 22 | [dfa-mobile](apps/dfa-android/AGENTS.md) `apps/dfa-android/` | Channel (Android) | 2 | 11 | Offline-first Kotlin/Compose field app: enrolment and PIN/biometric sign-in, encrypted local portfolio, member/application/signing/meeting/receipt/custody/follow-up flows, signed receipts, push-then-pull sync. |
| 23 | [migration-service](services/migration-service/AGENTS.md) `services/migration-service/` | Business support service | 3 | 5 | Standalone service with its own staging schema (D-18): bilingual XLSX/CSV load templates, history and balance loan-load modes via smss-loan-math, validation report, book rebuilding with evidence, balance-confirmation SMS, cutover runbook. |
| 24 | [qa-e2e](tests/e2e/AGENTS.md) `tests/e2e/` | Test suite | 3 | 0 | Mandatory end-to-end scenario suites A–D plus restructure, month-end and onboarding; platform go-live acceptance; performance and DR evidence. |

"Reqs owned" counts requirement and report IDs defined in that package's SPEC.md. Business-rule (BR-*) and NFR table IDs sit in the shared core.

## Build order

**Wave 0 – foundations (start immediately):** 01 platform-compose, 02 smss-chassis, 04 smss-loan-math

**Wave 1 – platform services:** 03 cdc-relay, 05 institution-iam, 06 rule-engine, 14 payment-tracker, 15 integration-hub, 16 provider-sim, 17 notifications, 18 documents, 19 audit, 20 exceptions-recon

**Wave 2 – business services and channels:** 07 customer-origination, 08 loan-servicing, 09 collections, 10 finance, 11 compliance-reporting, 12 aml, 21 web-workspace, 22 dfa-mobile

**Wave 3 – cross-cutting consumers and acceptance:** 13 sector-reports, 23 migration-service, 24 qa-e2e

```
Wave 0  smss-chassis ─┬─> every service
        smss-loan-math ┼─> customer-origination, loan-servicing, finance, dfa-mobile, migration-service
        platform-compose ┘
Wave 1  institution-iam, rule-engine, payment-tracker, integration-hub <─> provider-sim,
        notifications, documents, audit, exceptions-recon, cdc-relay
Wave 2  customer-origination ─> payment-tracker ─> loan-servicing ─> finance
        collections (incl. dfa-sync) <─> dfa-mobile;  compliance-reporting;  aml;  web-workspace
Wave 3  sector-reports, migration-service, qa-e2e (suites A–D, month-end, onboarding, isolation)
```

### Status and next steps (as of 2026-12-06)

From here the work goes **one service at a time**. Each service is built through its own `/implement-spec` runs and is finished before the next one starts. [docs/agents/implement-spec.md](docs/agents/implement-spec.md) covers how the skill runs; `scripts/service-status.sh <service>` shows which tickets are READY or BLOCKED; `.scratch/INDEX.md` is the blocker graph.

**Where we are.**
- 30 of 343 tickets are done.
- smss-loan-math is done (10/10).
- smss-chassis is done except #09, #11, #12, #15 and #17, which wait for the audit, provider-sim and institution-iam contracts.
- platform-compose #01–#08 are done, so Phase A1 is complete. #09 (CI pipeline) waits for qa-e2e. #10–#14 are new `needs-triage` tickets: `minimal`/`core` profiles, safe stack reset, layering check gate, layered-jar images and operator runbook.
- No service has published a contract or started code yet.

**Where to start.**
1. Merge `improve-project-structure` into `main`, so every later branch starts from the current docs and `scripts/check-scope.sh`.
2. Start Phase A at row **A2**: run `/implement-spec institution-iam`. It runs ticket #01 in contract mode. That contract blocks 52 tickets and smss-chassis #17.
3. Then run A3 (audit) and A4 (provider-sim). Together with A2 they unblock the smss-chassis remainder (B1). After that, go on down the Phase A list in merge order.
4. Optional side track: triage platform-compose #10–#14. #10 and #11 help most on the 16 GB Docker budget.

**Why contracts come first.** Almost every cross-service blocker in the ticket graph points at another service's `#01 Publish the … contract` ticket. With all contracts published, each service in the order below can go from skeleton to done in one pass, using stubs behind the `client` layer for anything not built yet. Without them, any service stalls after a ticket or two.

#### Phase A – publish every contract (short runs, one service at a time)
For each row, run `/implement-spec <service>`. While `#01` is open the skill is in contract mode: it writes only `<pkg-dir>/contracts/`, its `CONTRACTS.md`, `CONTRACTS-INDEX.md` and a `CC-NNN` ledger entry, with no service code. Merge each contract MR before starting the next row.

| # | Service | Run | Why here |
|---|---|---|---|
| A1 | platform-compose | #06 backups/PITR, #07 status page | **Done**; qa-e2e #13 needed #06 |
| A2 | institution-iam | contract | Blocks 52 tickets and chassis #17 |
| A3 | audit | contract | Unblocks chassis #09 (audit outbox) |
| A4 | provider-sim | contract | Unblocks chassis #11 (simulated clock) |
| A5 | documents | contract | Blocks 30 tickets |
| A6 | rule-engine | contract | Blocks 26 tickets |
| A7 | integration-hub | contract | Blocks 23 tickets |
| A8 | customer-origination | contract | Blocks 22 tickets |
| A9 | loan-servicing | contract | Blocks 21 tickets |
| A10 | collections | contract | Blocks 17 tickets |
| A11 | finance | contract | Blocks 14 tickets |
| A12 | payment-tracker | contract | Blocks 13 tickets |
| A13 | compliance-reporting | contract | Blocks 13 tickets |
| A14 | exceptions-recon | contract | Blocks 12 tickets |
| A15 | notifications | contract | |
| A16 | aml | contract | |
| A17 | cdc-relay | contract | |
| A18 | migration-service | contract | |
| A19 | sector-reports | contract | |
| A20 | web-workspace | contract (BFF) | |
| A21 | dfa-mobile | contract (DFA consumer contracts) | Needs collections and institution-iam contracts |

Contract runs are small, so two or three can run side by side in separate worktrees if the team wants to go faster. The order above is the merge order.

#### Phase B – build each service to completion, in this order
For each row, run `/implement-spec <service>`. The skill takes every READY ticket of that service, which in this order is all of them, builds them, reviews once, runs `scripts/finish-service.sh` and prints the MR. Merge the MR, then move to the next service. For a large service, give the skill a narrower ticket list when it asks "Build these?", then run `/implement-spec` again after that MR merges. This repeats until the service has no open tickets.

| # | Service | Tickets | Must come after |
|---|---|---|---|
| B1 | smss-chassis (remaining) | 5: #09, #11, #12, #15, #17, then a new chassis release | A2–A4 |
| B2 | cdc-relay | 8 | B1 (event delivery that every consumer relies on) |
| B3 | institution-iam | 21 | B1 |
| B4 | rule-engine | 5 | B3 |
| B5 | audit | 4 | B1, B2 |
| B6 | exceptions-recon | 4 | B1 |
| B7 | documents | 5 | B1 |
| B8 | notifications | 6 | B1 |
| B9 | provider-sim | 15 | B1 (simulated clock) |
| B10 | integration-hub | 13 | B9 |
| B11 | payment-tracker | 7 | B10 |
| B12 | customer-origination | 29 | B4, B10, B11. Start of the critical path |
| B13 | loan-servicing | 23 | B2 (cdc-relay #03), B12 |
| B14 | collections (incl. dfa-sync) | 19 | B13 |
| B15 | finance | 20 | B13, B14 |
| B16 | compliance-reporting | 25 | B2 (cdc-relay #09), B12–B15 |
| B17 | aml | 6 | B12–B14 |
| B18 | sector-reports | 6 | B16 |
| B19 | migration-service | 9 | B12, B13, B15 |
| B20 | web-workspace | 24 | Every backend it fronts |
| B21 | dfa-mobile | 19 | B14 |
| B22 | qa-e2e | 14 | Everything above; A1 for #13 |
| B23 | platform-compose | #09 CI pipeline | B22 (qa-e2e #02) |

The "Must come after" column follows the ticket blockers in `.scratch/INDEX.md` where they exist. The rest is integration order: build a service after the services it calls or consumes, so the real service can replace its stub. Checked against the ticket graph, every service in this order closes all its tickets in its own phase, except qa-e2e, which needs A1 first.

**Capacity.** Within one `/implement-spec` run the skill fans out at most 2 implementers for Testcontainers services and 3 for libraries, platform-compose, web-workspace and dfa-mobile. Implementer workers skip live-stack tests, and the full build runs once at the end on the 16 GB Docker budget.

## Coverage check
All 426 requirement, rule and report IDs in the SRS appear in exactly one place: either one package's SPEC.md or the shared core. Every SRS section heading is included, with §18.2 in `contracts/CONTRACTS-INDEX.md`. The only intentional overlaps are:
- **SIM-007 (simulated time):** the clock abstraction is built in smss-chassis, and the clock-advance API in provider-sim.
- **DFA sync sections 14.5–14.8:** owned by collections as the server side. dfa-mobile gets them as marked reference copies so it can build the client side.

## Repository and runtime (D-14 to D-19)
```
settings.gradle.kts, build-logic/        Gradle Kotlin DSL root + convention plugins   (platform-compose)
deploy/docker-compose.yml                 whole system: infra containers + one service per app (platform-compose)
libs/smss-chassis/*, libs/smss-loan-math  versioned artifacts published to the Compose Maven repo
services/<name>/                          one standalone Spring Boot app per service, own Dockerfile
apps/web-workspace/                       React + TypeScript SPA and Spring Boot BFF
apps/dfa-android/                         separate Android Gradle build
tests/e2e/                                Gradle test module (qa-e2e)
<pkg-dir>/contracts/                      OpenAPI, event JSON Schemas, reporting-view.yaml of that owner
<pkg-dir>/issues/                         that package's tickets (index: .scratch/INDEX.md)
contracts/                                CONTRACTS-INDEX.md and CHANGE-REQUESTS.md (cross-package)
```
Infrastructure containers: PostgreSQL (+ reporting PostgreSQL), Keycloak, Temporal + UI, APISIX + etcd, Vault, MinIO, ClamAV, Reposilite (Maven repo), OpenTelemetry collector, Prometheus, Grafana, Loki, Tempo. Services share no build module and no database schema; each can be rebuilt and redeployed alone with `docker compose up -d --build <service>`.

## Code structure (D-27 to D-32)
Every Spring Boot service is one app with one schema and a traditional layered structure: `controller / service / repository / entity / dto / mapper / event / client / workflow / scheduler / config / exception`. It uses Spring Data JPA, with native SQL for batch paths, Java records for DTOs, MapStruct and no Lombok. There is no DDD, no CQRS and no Spring Modulith. Events still go through the transactional outbox and Debezium CDC. The package tree is in each service's AGENTS.md.

## Gap status
Every gap found while splitting has been closed with the product owner. That covers 13 contract gaps, 5 extra cross-service gaps, the device-integrity conflict with INT-005, and the 5 added packages. Each decision is recorded in `DECISIONS.md` (D-01 to D-34, including the layered code structure D-27 to D-32) and merged into `contracts/CONTRACTS-INDEX.md` and every affected package's `CONTRACTS.md` and `AGENTS.md`. Ownership confirmed (D-25):
- §13.2 generic approvals and task inbox → institution-iam (contract D-24)
- Reporting store/projector and §20.1–20.5 → compliance-reporting (D-09); FR-SHR-111 and §20.6 → sector-reports
- §12.6 → aml service; loan insurance → loan-servicing module (D-13)
- INT-005 requirement → integration-hub; enforced by internal Compose networks in platform-compose
- Added packages: platform-compose (D-14/15), smss-chassis (D-16), smss-loan-math (D-17), migration-service (D-18), qa-e2e (D-19)
- Deferred: FR-DFA-004 (D-26)

## Source
`SMSS_SRS_v1.0-mock_Simulated_Integrations.docx`, dated 4 Dec 2026, prepared for Blessed Mind Company Limited and BRAC IT Services Limited. Classification: Confidential.
