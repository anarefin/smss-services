# SMSS – Claude Code project instructions

SMSS is a multi-tenant lending platform for Tier 2 microfinance providers in Tanzania (SRS v1.0-mock). Every outside party is simulated. This file is loaded in every session; keep it under 200 lines and change it only by MR.

## Before you write code
- Work on **one package per session**. Find its directory below, read its `CLAUDE.md` (it imports `AGENTS.md`), and edit only that directory. It holds everything the package owns: `SPEC.md`, `CONTRACTS.md`, published contracts in `contracts/` and tickets in `issues/`.
- Binding sources, in order of precedence: `DECISIONS.md` (wins on conflict) → the package `SPEC.md` → `SHARED-CORE.md`. These files are large: search by requirement or section ID rather than reading them whole.
- Contracts first: code only against `contracts/CONTRACTS-INDEX.md` and the published files in the owner's `<pkg-dir>/contracts/`. If something is missing, add a row to `contracts/CHANGE-REQUESTS.md`; never invent an endpoint, event or field.
- At session start, after rebasing on `main`, read `CONTRACT-CHANGES.md`: adopt every CC whose line for your service is `PENDING` before any new work.
- If a requirement is ambiguous, stop and ask; don't guess at regulatory behaviour.

## Packages
| Directory | Package | Kind |
|---|---|---|
| `deploy/` | platform-compose | Infrastructure |
| `libs/smss-chassis/` | smss-chassis | Library |
| `services/cdc-relay/` | cdc-relay | Infrastructure service |
| `libs/smss-loan-math/` | smss-loan-math | Library |
| `services/institution-iam/` | institution-iam | Platform service |
| `services/rule-engine/` | rule-engine | Platform service |
| `services/customer-origination/` | customer-origination | Business service |
| `services/loan-servicing/` | loan-servicing | Business service |
| `services/collections/` | collections | Business service |
| `services/finance/` | finance | Business service |
| `services/compliance-reporting/` | compliance-reporting | Business service |
| `services/aml/` | aml | Platform service |
| `services/sector-reports/` | sector-reports | Platform service |
| `services/payment-tracker/` | payment-tracker | Platform service |
| `services/integration-hub/` | integration-hub | Platform service |
| `services/provider-sim/` | provider-sim | Platform service (test double) |
| `services/notifications/` | notifications | Platform service |
| `services/documents/` | documents | Platform service |
| `services/audit/` | audit | Platform service |
| `services/exceptions-recon/` | exceptions-recon | Platform service |
| `apps/web-workspace/` | web-workspace | Channel (BFF + SPA) |
| `apps/dfa-android/` | dfa-mobile | Channel (Android) |
| `services/migration-service/` | migration-service | Business support service |
| `tests/e2e/` | qa-e2e | Test suite |

## Non-negotiables (SRS §2.4 and decisions)
- Tenancy: every table has `mfi_id NOT NULL`, an RLS policy and `FORCE ROW LEVEL SECURITY`; every connection goes through the smss-chassis tenant context. A query without a tenant returns zero rows.
- One owner per record: never read or write another service's schema. Other data arrives only through APIs or events.
- Events: save the entity and its outbox row in the same `@Transactional` service method; Debezium CDC publishes (D-30). Consumers record `event_id` in the inbox before acting.
- Every state-changing POST/PATCH needs an `Idempotency-Key`; errors are RFC 9457 problem+json with a stable code.
- Money: `BigDecimal` / chassis Money, NUMERIC(18,2), never `double` or `float`. Keep value date, posting date and accounting period separate.
- Financial records are never updated in place or deleted: reverse and replace under maker-checker.
- No call to any host outside the Compose network (INT-005); all providers go through integration-hub to provider-sim. Records produced that way carry `provider_mode = SIMULATED`.
- Rule values come from the rule engine (`POST /evaluate`); record the rule key and version on every decision. Never hard-code a regulatory value.

## Contract changes (`CONTRACT-CHANGES.md`, see `developer-guide.md` §6)
- The owner changes its contract only in its own branch `contracts/<owner>/CC-NNN-name`: `<pkg-dir>/contracts/`, its `CONTRACTS.md`, `CONTRACTS-INDEX.md` and a new `### CC-NNN` ledger section with one `PENDING` line per consumer. That branch merges to `main` before any code that uses it.
- Additive by default; a breaking change gets a new version (`/v2` or event `schemaVersion`), and the old version is served until every consumer is `DONE`.
- A consumer adopts inside its own service and changes only its own `- [ ] <service>:` ledger line (`IN-PROGRESS` → `DONE`/`N/A`).

## Code style (D-27 to D-32)
- Traditional layered Spring Boot: `controller / service / repository / entity / dto / mapper / event / client / workflow / scheduler / config / exception`.
- Spring Data JPA, with native SQL or JdbcTemplate for batch paths; Java records for DTOs; MapStruct; Flyway.
- Business logic only in `@Service` classes; entities never leave the service layer.
- Not used: DDD, CQRS, Spring Modulith, hexagonal ports inside services, Lombok, ArchUnit, jOOQ.
- Shared code only through versioned `smss-chassis` / `smss-loan-math` artifacts pinned per service (D-16, D-17); never a `project(...)` dependency.

## Tests
- Each acceptance criterion (Given / When / Then) becomes an automated test named after its requirement ID.
- Component tests use real PostgreSQL (Testcontainers) with RLS on. Add an RLS test for every new table.
- Coverage: at least 90 % lines on the `service` package; loan math 100 % branches with golden vectors.

## Git and merge requests (GitLab)
- Branch per service and requirement group: `<service>/<REQ-ID>-short-name`; contract changes use `contracts/<owner>/CC-NNN-short-name`.
- Before finishing a service branch, run `scripts/check-scope.sh` (or `scripts/finish-service.sh`, which runs it).
- Commit messages start with the requirement IDs. One MR per requirement group; fill the MR template checklist.
- Don't change files owned by another package, the root `CLAUDE.md`, `settings.gradle.kts` or `deploy/docker-compose.yml` unless that is your package; open an MR to the owner instead.
- Never commit secrets, `.env` files or `CLAUDE.local.md`.

## Running things
```bash
./gradlew :services:<name>:build
docker compose -f deploy/docker-compose.yml up -d --build <name>
```
Simulated time and scenario triggers: provider-sim `/sim/v1/*` (SRS §19.4–19.5), non-production only.

## Agent skills

### Implementing a service with `/implement-spec`

Before following the `/implement-spec` skill, read `docs/agents/implement-spec.md`. It sets the spec, ticket scope, integration branch and closing steps for this repo, and overrides the skill where they differ. Developer view: `developer-guide.md`.

### Issue tracker

Local markdown: one file per ticket at `<pkg-dir>/issues/NN-slug.md`, indexed in `.scratch/INDEX.md`. See `docs/agents/issue-tracker.md`.

### Triage labels

The five default roles (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`), recorded in each ticket's `**Status:**` line. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: root `GLOSSARY.md` (lazy) and `DECISIONS.md` as the decision log. See `docs/agents/domain.md`.
