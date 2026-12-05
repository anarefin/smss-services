# 19: Audit search and read-only examiner and auditor access

**Requirements:** UI for FR-SHR-072

**What to build:** Internal auditors and time-boxed BoT examiners or external auditors search the audit trail by actor, entity, action and date and export the results. Their sessions are read-only everywhere: every create, approve or decide action is hidden, and the server refuses any that are forced.

**Blocked by:** #03 Audit of sensitive-screen views and exports; audit#01 Publish the audit contract: POST /audit-records, audit record schema, search/export and root-hash verification APIs

**Status:** ready-for-agent

- [ ] Audit search with filters and cursor pagination; results export is itself audited.
- [ ] Read-only roles see no state-changing actions; a forced call returns 403 from the service.
- [ ] Guest access shows its expiry time and ends automatically.
