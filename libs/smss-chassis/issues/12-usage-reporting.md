# 12: Daily platform.UsageReported publisher (D-23)

**Requirements:** None in SPEC.md (D-23)

**What to build:** A service declares its meters and counts usage; once a day (on the chassis clock) the library publishes one platform.UsageReported per MFI and meter (mfi_id, meter, quantity, date, tariff profile for provider calls) through the outbox, for institution-iam to aggregate.

**Blocked by:** #04 Transactional outbox + §18.3 event envelope; #11 Clock abstraction with simulated time (SIM-007)

**Status:** ready-for-agent

- [ ] Counting is safe under concurrency and per MFI.
- [ ] One event per MFI, meter and day; re-running the daily job does not publish duplicates.
- [ ] Provider-call meters carry the tariff profile.
- [ ] The counter table has mfi_id NOT NULL, RLS and an RLS test.
- [ ] Events validate against the published schema.
