# 01: Publish the documents contract

**Requirements:** None directly (contract publication; D-09, D-12)

**What to build:** documents has no API in §18.2, but eight services call it to store and render files. Publish the OpenAPI 3.1 description for uploading, fetching, listing and versioning documents with their metadata. Also cover publishing versioned templates and rendering a template in English or Kiswahili to PDF/A. Add the `documents.TemplatePublished` event schema and the reporting view. Callers (customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, institution-iam, migration-service) can then code against stubs.

**Blocked by:** None (can start immediately)

**Status:** done

- [x] OpenAPI 3.1 covers document upload, metadata read, content download, list by owner record, new version of an existing document, template publish/list, and render-template-to-document
- [x] Document metadata in the contract: mfi_id, owner record, type, version, hash, size, uploaded by, retention class (FR-SHR-060)
- [x] Render request names template type (KFS, agreement, guarantor disclosure, refusal letter, notices, statements, settlement declaration, opening-balance certificate), language (English/Kiswahili), template version (optional, defaults to current) and data payload; response returns a stored PDF/A document reference
- [x] Upload responses document rejection codes for infected files, oversize files and unsupported types as RFC 9457 problem+json with stable codes
- [x] Every state-changing POST requires an `Idempotency-Key`
- [x] JSON Schema for `documents.TemplatePublished` (template, language, version) in the §18.3 envelope, with a contract test
  - Deferred part (developer decision, CC-006): the schema (`contracts/events/TemplatePublished.json`, §18.3 envelope by `$ref`) and its example fixture (`contracts/events/examples/TemplatePublished.example.json`) are published, pass `lintContracts`, and the example (plus four negative variants) was validated against the schema with Python `jsonschema` draft 2020-12. The executable JUnit contract test needs code under `src/`, which a contract branch may not touch; it is built in documents#02 against that fixture, and documents#02 gets a matching acceptance box in its service run.
- [x] Reporting view column list published (D-09)
- [x] Delivered in a `contracts/documents/CC-NNN-...` branch with a CONTRACT-CHANGES ledger section and one PENDING line per consumer; CONTRACTS-INDEX updated
- [x] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
  - web-workspace#01 has not published its screen map: the list endpoints (`GET /documents` by owner record and filters, `GET /documents/{id}/versions`, `GET /templates`, `GET /templates/{id}/versions`, `GET /retention-classes`) are derived from SPEC, the callers' CONTRACTS.md and web-workspace#21, as in CC-003/CC-004; re-check against the screen map when it is published.
