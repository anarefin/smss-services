# 30: Daily usage metering

**Requirements:** None in SPEC (D-23)

**What to build:** Once a day the service publishes platform.UsageReported per MFI for the meters it owns (e.g. members, applications, NIDA verifications, CRB enquiries with tariff profile) so institution-iam can build the monthly usage statement.

**Blocked by:** #16 Credit bureau enquiry through the hub; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Daily scheduler emits one platform.UsageReported per MFI and meter (mfi_id, meter, quantity, date; provider calls carry the tariff profile) through the outbox
- [ ] Re-running the same day does not double-report
- [ ] Tests named after D-23
