# 11: Clock abstraction with simulated time (SIM-007)

**Requirements:** SIM-007

**What to build:** Every service and simulator reads business time through one chassis clock. In Dev, Test and Demo the clock follows the environment's simulated time as advanced through provider-sim (for example by 30 days), so accrual, DPD, notice clocks, statements and month-end can be shown without waiting; in UAT and Pre-production it is fixed to real time.

**Blocked by:** #09 Audit outbox writer (D-03); platform-compose#08 Environment profiles with simulated-time switch and data rules; provider-sim#01 Publish the provider-sim contract (control API, simulated provider surfaces, interim formats)

**Status:** ready-for-agent

- [ ] All chassis components (outbox occurred_at, idempotency expiry, schedulers) read time through the clock.
- [ ] Given simulated time is enabled, when provider-sim advances the clock by 30 days, then every service using the chassis reads the advanced time within a bounded refresh interval.
- [ ] Time only moves forward; a request to move it back is refused.
- [ ] Every clock change observed is audited through the audit outbox.
- [ ] Given the UAT or Pre-production profile, then the clock returns real time and ignores any offset.
- [ ] Scheduled jobs fire on simulated time when it is enabled.
