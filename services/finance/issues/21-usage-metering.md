# 21: Daily usage metering

**Requirements:** None by ID (D-23)

**What to build:** finance publishes a daily `platform.UsageReported` per MFI for the meters it owns (for example journals posted and statements imported), so institution-iam can build the monthly usage statement.

**Blocked by:** #04 Posting engine tracer: LoanActivated to balanced journal; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] A daily job emits one `platform.UsageReported` per MFI and meter via the outbox in the same transaction as its run record
- [ ] Rerun for the same date emits no duplicates; run table has `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] Open question: finance's meter list is not defined in D-23
