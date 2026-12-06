# 01: Publish the documents contract

**Requirements:** None directly (contract publication; D-09, D-12)

**What to build:** documents has no API in §18.2, but eight services call it to store and render files. Publish the OpenAPI 3.1 description for uploading, fetching, listing and versioning documents with their metadata. Also cover publishing versioned templates and rendering a template in English or Kiswahili to PDF/A. Add the `documents.TemplatePublished` event schema and the reporting view. Callers (customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, institution-iam, migration-service) can then code against stubs.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI 3.1 covers document upload, metadata read, content download, list by owner record, new version of an existing document, template publish/list, and render-template-to-document
- [ ] Document metadata in the contract: mfi_id, owner record, type, version, hash, size, uploaded by, retention class (FR-SHR-060)
- [ ] Render request names template type (KFS, agreement, guarantor disclosure, refusal letter, notices, statements, settlement declaration, opening-balance certificate), language (English/Kiswahili), template version (optional, defaults to current) and data payload; response returns a stored PDF/A document reference
- [ ] Upload responses document rejection codes for infected files, oversize files and unsupported types as RFC 9457 problem+json with stable codes
- [ ] Every state-changing POST requires an `Idempotency-Key`
- [ ] JSON Schema for `documents.TemplatePublished` (template, language, version) in the §18.3 envelope, with a contract test
- [ ] Reporting view column list published (D-09)
- [ ] Delivered in a `contracts/documents/CC-NNN-...` branch with a CONTRACT-CHANGES ledger section and one PENDING line per consumer; CONTRACTS-INDEX updated
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
