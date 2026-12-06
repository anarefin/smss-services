# 05: Audit search and export for internal auditors and BoT examiners

**Requirements:** FR-SHR-072

**What to build:** Internal auditors and BoT examiners search their own MFI's audit log by actor, action, entity, date range and source, and export the result. The export itself is audited and comes with the day root hashes so the examiner can verify integrity.

**Blocked by:** #03 Append-only ingestion of audit records from every service; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] Test FR-SHR-072: Given an internal auditor of MFI A, when searching, then only MFI A records are returned; with MFI B IDs the response is 404.
- [ ] Only internal auditor and BoT examiner roles may search and export; others get a stable problem code.
- [ ] Search is cursor-paginated (max 500) with explicit filters.
- [ ] Export requires Idempotency-Key, is stored through documents, includes the root hashes for the days covered, and writes its own audit record.
- [ ] Personal data in results follows chassis masking.
- [ ] Open question: export file format and whether AML case activity is excluded from examiner exports (tipping-off).
