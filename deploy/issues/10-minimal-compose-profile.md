# 10: `minimal` and `core` Compose profiles with optional dependencies

**Requirements:** §21.5 (developer machine budget; no requirement ID), D-14

**What to build:** Two Compose profiles so a developer can run only the lending path instead of the whole default set. Infrastructure keeps no profile and always starts. Every business and platform service gets either `profiles: [minimal, core]` (on the lending path) or `profiles: [core]` (everything else). `obs` and `av` stay opt-in as they are now. A dependency that may be absent under `minimal` is written `{condition: service_healthy, required: false}`, so the same `deploy/docker-compose.yml` works under both profiles with no override file. Pattern taken from BitsPay `deploy/docker-compose.yml`.

**Blocked by:** #02 Compose infrastructure stack with health checks and per-service entry template

**Status:** needs-triage

- [ ] `docker compose --profile minimal up -d` starts the infrastructure and only the `minimal` services, and every container reports healthy.
- [ ] `docker compose --profile core up -d` starts what the default set starts today; no service is lost.
- [ ] No `depends_on` fails under `minimal`: a dependency outside the active profile is marked `required: false`, and a static test (in `deploy/scripts/`) checks that every `depends_on` target is either in the same profiles or marked optional.
- [ ] The memory table in `deploy/README.md` and the header of `deploy/docker-compose.yml` give the measured `minimal` footprint next to the current default and `obs` figures.
- [ ] `deploy/templates/service.compose.yml` carries a `profiles:` line, and `deploy/scripts/new-service-entry` asks which profile a new service belongs to.
- [ ] Open question: which services make up `minimal`. Proposed starting set (smallest set that runs the qa-e2e smoke scenario and suite A, member to loan): institution-iam, rule-engine, customer-origination, loan-servicing, collections, payment-tracker, finance, integration-hub, provider-sim, cdc-relay, audit. Confirm, and confirm the memory target (proposed ≤ 6 GB [Default]).

## Comments

- Source: BitsPay comparison, 2026-12-06. BitsPay's `minimal` profile holds the payment path (8 services plus web) and `core` holds everything; its `connect-init` and `seeder` list every app with `required: false` so they work under either profile.
