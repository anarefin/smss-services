# 06: Daily usage metering

**Requirements:** None from SPEC (D-23)

**What to build:** documents publishes a daily `platform.UsageReported` per MFI for the meters it owns, for example documents stored, storage used and renders, so institution-iam can build the monthly usage statement.

**Blocked by:** #03 Encrypted document store with metadata and versions; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] A daily scheduled job emits one `platform.UsageReported` per MFI and meter (mfi, meter, quantity, date) via the outbox in the same transaction as its run record
- [ ] Re-running for the same date does not emit duplicates
- [ ] Run record table has `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] Open question: the exact meter list for documents is not defined in D-23
