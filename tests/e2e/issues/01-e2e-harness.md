# 01: End-to-end harness: bring up the Compose stack, seed MFIs, drive provider-sim and simulated time

**Requirements:** None in SPEC.md (D-19 harness)

**What to build:** A Gradle test module with no service code that starts the full Compose stack, waits for health, creates test MFIs at chosen tenancy levels through institution-iam, obtains Keycloak tokens per role, calls services through APISIX, drives provider-sim scenario triggers (§19.4) and POST /sim/v1/clock/advance, resets an MFI's simulator state, and writes an evidence report per scenario. A smoke scenario proves the loop end to end.

**Blocked by:** institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; provider-sim#01 Publish the provider-sim contract (control API, simulated provider surfaces, interim formats)

**Status:** ready-for-agent

- [ ] One command starts the stack, runs the selected suites and tears down.
- [ ] Helpers exist for: MFI creation at levels 1, 2 and 3; tokens per role; Idempotency-Key generation; waiting for an event-driven outcome with timeout; provider-sim triggers, outbox inspection and clock advance; per-MFI reset.
- [ ] Scenarios can run against contract stubs when a service is not ready, and switch to the real service by configuration.
- [ ] Each scenario writes evidence (requests, responses, simulator inbox/outbox snapshots) to a report.
- [ ] Smoke scenario: stack up, MFI seeded, clock advanced by one day, health of every service green.

## Comments

- BitsPay comparison, 2026-12-06. These are design notes; keep JUnit 5 as the stack.
  - **Seeding through APIs only:** BitsPay's seeder never writes to a database. It runs ordered steps, each with a timeout:
    - `await-platform-ready`: every service ready and every CDC path running
    - `verify-sandbox-profile`: refuse unless the env profile allows seeding
    - then the data steps

    Every write uses a deterministic `Idempotency-Key seed-<step>-<n>`, so re-running creates nothing and never moves money twice. The MFI-seeding helper here should behave the same.
  - **Flow-ordered suites:** BitsPay's API suites run in folders by SRS flow (`00 Setup & health`, `01 …`, …, `99 Destructive`, excluded by default). IDs created by earlier steps are carried to later ones through a git-ignored state file, and secrets are blanked from that file after the run. Output is a JUnit XML report for CI.
  - **Slow tests:** tests that wait on clock advances are tagged slow and skipped by default.
  - **Reset between suites:** the full stack reset (platform-compose#11) plus provider-sim per-MFI reset (provider-sim#03).
