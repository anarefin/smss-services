# 15: Data subject request log, retention schedules and breach register support

**Requirements:** FR-SHR-092

**What to build:** Library support so each service can log data subject requests (access, correction) handled through the MFI, attach a retention class to each record type with a configurable retention schedule, and record personal-data breaches for the notification workflow to the Personal Data Protection Commission.

**Blocked by:** #09 Audit outbox writer (D-03); #11 Clock abstraction with simulated time (SIM-007)

**Status:** ready-for-agent

- [ ] A data subject request (access or correction) is logged with requester, MFI, type, dates and outcome, and answered through the MFI.
- [ ] Each record type declares a retention class; schedules are configuration with OI-06 defaults (10 years after relationship / financial year) [Default].
- [ ] Records past retention are listed for a reviewed deletion batch; nothing is deleted automatically.
- [ ] Tables have mfi_id NOT NULL, RLS and RLS tests.
- [ ] Open question: which service hosts the breach register and runs the PDPC notification workflow (a library cannot own a workflow or screens); confirm owner before building beyond the shared recording API.
- [ ] Open question: final retention periods per record class (OI-06).
