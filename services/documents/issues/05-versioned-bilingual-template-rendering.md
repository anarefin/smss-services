# 05: Versioned bilingual templates rendered to PDF/A

**Requirements:** FR-SHR-061

**What to build:** Templates for the KFS, loan agreement, guarantor disclosure, refusal letter, notices, statements, settlement declaration and opening-balance certificate are published as versioned data in English and Kiswahili. Each publish emits `documents.TemplatePublished`. A calling service asks for a template type, language and data payload. It gets back a stored PDF/A document that records the template version used. Earlier versions stay renderable so a past document can be reproduced exactly.

**Blocked by:** #03 Encrypted document store with metadata and versions

**Status:** ready-for-agent

- [ ] Flyway creates template tables (type, language, version, status, content reference); `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-SHR-061: Given a published template version, when a new version is published, then the old version is unchanged and still renderable, and `documents.TemplatePublished` (template, language, version) is saved to the outbox in the same transaction
- [ ] FR-SHR-061: Given a render request for each listed template type in English and in Kiswahili, when rendered, then the output validates as PDF/A and is stored as a document with template type, language and version in its metadata
- [ ] FR-SHR-061: Given a render request for a language with no published version, when rendered, then problem+json with a stable code is returned and nothing is stored
- [ ] Render and publish POSTs require `Idempotency-Key`; a replayed render returns the same document
- [ ] Rendering uses only template data and the request payload; no regulatory value (rates, limits) is computed or hard-coded in documents
- [ ] Audit record via audit_outbox for each template publish
- [ ] Tests named after FR-SHR-061; ≥90 % line coverage on the service package
- [ ] Open question: whether template publishing needs maker-checker and who may publish (SSE vs MFI); SPEC does not say
- [ ] SSE templates are registered global tables (G1); MFI overrides are tenant-scoped rows that take precedence when present.
