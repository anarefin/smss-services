# 08: Environment profiles with simulated-time switch and data rules

**Requirements:** SIM-007 (environment switch only; clock library owned by smss-chassis)

**What to build:** Each environment profile (Dev, Test/QA, UAT, Pre-production, Demo) sets whether simulated time may be advanced and which data seeds may be loaded. In Dev, Test and Demo the provider-sim clock advance is enabled; in UAT and Pre-production the clock is fixed to real time and the advance endpoint is unavailable.

**Blocked by:** #02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [x] The simulated-time switch is a single per-environment setting read by every service and provider-sim.
- [ ] In Dev, Test and Demo profiles, advancing the clock through provider-sim succeeds; in UAT and Pre-production it is refused (SIM-007).
  Not met: provider-sim's `POST /sim/v1/clock/advance` is not built; the switch it must honour is wired and tested (`SMSS_SIMULATED_TIME_ENABLED`), CHANGE-REQUESTS #6.
- [x] Profiles reference only synthetic or anonymised data seeds; no profile mounts production data (§21.5).
- [x] A smoke test per profile checks the switch value seen by a sample service.
