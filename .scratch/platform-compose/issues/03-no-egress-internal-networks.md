# 03: No-egress internal networks and automated egress-refused test

**Requirements:** INT-005 (enforcement and test; requirement text owned by integration-hub, D-25)

**What to build:** All workload containers – services, integration-hub and provider-sim – sit only on internal Compose networks with no route to the internet, while build-time package mirrors stay reachable only from the build. An automated test, runnable in every environment profile, starts a probe on the workload network and proves that a connection to an internet host is refused.

**Blocked by:** #02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [ ] Every workload container is attached only to internal networks; only APISIX publishes a port to the host.
- [ ] Build-time mirrors (Maven repository, image registry) are not reachable from any running workload.
- [ ] Test INT-005: Given the stack is up, when a probe on the workload network opens a connection to an external host, then the connection is refused and the test passes; the test fails if any connection succeeds.
- [ ] The no-egress test runs in every environment profile and in CI.
- [ ] A Compose entry created from the template inherits the internal-only networks without extra configuration.
