# 03: Bilingual load templates and staging load with identity and count checks

**Requirements:** FR-MIG-001, §23.2 Identity, §23.2 Counts

**What to build:** An SSE migration operator downloads the standard XLSX/CSV templates with a data dictionary in Kiswahili and English, the MFI fills them, and the operator uploads them as a load batch into staging. Each row is parsed and checked; identity and count checks run and their results appear in the batch's validation results. Nothing leaves staging.

**Blocked by:** #02 Service skeleton – boots on smss-chassis with the staging schema, tenancy, outbox/inbox and Compose health

**Status:** ready-for-agent

- [ ] Templates exist for branches, centres, staff, members, groups, group memberships, guarantors, active loans (both load modes), collateral, customer liabilities, GL opening trial balance and bank accounts, each with a data dictionary in Kiswahili and English; both XLSX and CSV are accepted.
- [ ] Uploading a batch requires `Idempotency-Key`; the same file uploaded twice with the same key creates one batch.
- [ ] Every staging table has `mfi_id NOT NULL`, RLS and FORCE ROW LEVEL SECURITY, with an RLS test per table.
- [ ] Malformed rows (wrong type, missing mandatory column) are reported with row number, column and a stable code, in the operator's language.
- [ ] Identity: Given a member with an invalid NIDA format or a duplicate NIDA within the MFI, when validated, then the row is reported for fixing or marked kyc_pending (member cannot borrow again until verified).
- [ ] Counts: members, active loans and total portfolio are compared with the MFI's own declared figures and every difference is listed for explanation.
- [ ] Each batch and its results are audited via audit_outbox.
- [ ] Tests are named after FR-MIG-001; ≥ 90 % line coverage on the service package.
