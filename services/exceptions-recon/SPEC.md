# exceptions-recon – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** One exception model across services with severity, owner, ageing and SLA; dead-lettered events land here; critical paging; close blockers.

---

### 13.7 Exceptions and reconciliation queue (event)

- **FR-SHR-080** One exception model across services: type, severity
  (critical, financial, operational), MFI, branch, source record, owner,
  created, ageing, SLA, status, resolution, approver. Nothing is
  dropped; every failed or contradictory event lands here.

- **FR-SHR-081** Critical exceptions page the finance lead and SSE
  on-call; blocked closes show the exceptions blocking them.
