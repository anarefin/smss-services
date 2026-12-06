# 08: Relay usage metering and handling exceptions.StatusChanged for its dead-letters

**Requirements:** None in SPEC.md (D-04, D-23)

**What to build:** The relay reports its own usage (events delivered per MFI per day) as platform.UsageReported and consumes exceptions.StatusChanged for dead-letters it raised, so a resolved dead-letter can be re-driven.

**Blocked by:** #04 Per-aggregate ordering, exponential-backoff retries and dead-lettering to exceptions-recon; exceptions-recon#01 Publish the exceptions-recon contract; smss-chassis#12 Daily platform.UsageReported publisher (D-23)

**Status:** ready-for-agent

- [ ] One platform.UsageReported per MFI and day for events delivered.
- [ ] Given exceptions-recon marks a relay dead-letter resolved for re-drive, then the relay redelivers that event once.
- [ ] Open question: D-04 says the relay has no outbox, yet its contract lists platform.UsageReported and audit records as published events; confirm whether the relay gets its own outbox table or reports usage another way.
