# 07: Simulated clock advance per environment

**Requirements:** SIM-007

**What to build:** A sim_operator can advance simulated time for the whole environment (for example by 30 days) with `POST /sim/v1/clock/advance`, so accrual, DPD, notice clocks, statements and month-end can be demonstrated without waiting. Simulators and every SMSS service read time through the one chassis clock abstraction, so they all see the advanced time. Time only moves forward, every change is audited, and the clock is fixed to real time in UAT and pre-production.

**Blocked by:** #04 Simulator console API access, audit and per-MFI state view; smss-chassis#11 Clock abstraction with simulated time (SIM-007)

**Status:** ready-for-agent

- [ ] SIM-007: Given Dev, Test or Demo, when a sim_operator advances the clock by 30 days, then simulators and services reading the chassis clock observe the new time
- [ ] SIM-007: an advance that would move time backwards (zero or negative offset, or a target before current simulated time) is rejected with a stable problem+json code and nothing changes
- [ ] SIM-007: in UAT and pre-production the advance call is rejected with a stable problem+json code and the clock stays on real time
- [ ] SIM-007 / OI-26: only the sim_operator role may advance time
- [ ] Every clock change is audited (actor, from, to, environment); requires Idempotency-Key
- [ ] Pending simulator timers (delayed callbacks, 24-hour pending payouts, provider reversal after one hour) fire according to simulated time after an advance
- [ ] Open question: the mechanism by which the chassis clock in other services obtains the simulated time (pull from provider-sim, pushed offset, or shared infrastructure store) — must be agreed with smss-chassis; SIM-001 allows provider-sim to call only the hub
- [ ] Tests named after SIM-007
