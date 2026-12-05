# smss-chassis – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Versioned chassis libraries each service pins by version (D-16): tenant context + RLS, outbox/inbox, idempotency, problem+json, Money, clock, field encryption/masking, event envelope, audit outbox, exception events, usage reporting, service-to-service JWT.

---

### 13.8 Data protection (call)

- **FR-SHR-090** Field-level encryption for NIDA number, phone and date
  of birth in addition to disk encryption; search on these through keyed
  hashes.

- **FR-SHR-091** Masking by role: field officers see full phone for own
  portfolio only; sector analysts never see personal data.

- **FR-SHR-092** Data subject requests (access, correction) logged and
  answered through the MFI; retention and deletion schedules per record
  class (OI-06); breach register and notification workflow to the
  Personal Data Protection Commission.

### 19.2 Provider Simulator Suite (SIM-007 clock abstraction only)

- **SIM-007** Simulated time. All services and simulators read time
  through one clock abstraction. In Dev, Test and Demo the clock can be
  advanced per environment (for example by 30 days) so accrual, DPD,
  notice clocks, statements and month-end can be shown without waiting.
  Time only moves forward, every change is audited, and the clock is
  fixed to real time in UAT and pre-production.
