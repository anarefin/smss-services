# 05: Daily usage metering

**Requirements:** None from SPEC (D-23)

**What to build:** exceptions-recon publishes a daily `platform.UsageReported` per MFI for the meters it owns, so institution-iam can build the monthly usage statement.

**Blocked by:** #03 Exception register: raise, list, assign, resolve; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] A daily scheduled job emits one `platform.UsageReported` per MFI (mfi, meter, quantity, date) via the outbox in the same transaction as its run record
- [ ] Re-running the job for the same date does not emit a duplicate
- [ ] Run record table has `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] Open question: which meter(s) exceptions-recon owns (e.g. exceptions raised) is not defined in D-23
