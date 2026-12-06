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
