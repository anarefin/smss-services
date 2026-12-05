# 03: Encrypted document store with metadata and versions

**Requirements:** FR-SHR-060

**What to build:** A calling service uploads a file for an owner record and gets back a document reference. Later it downloads the file, reads its metadata or adds a new version. Content sits in versioned S3-compatible storage, encrypted with a key specific to the MFI. The metadata records MFI, owner record, type, version, content hash, size, uploader and retention class. No MFI can read another MFI's documents.

**Blocked by:** #02 Service skeleton with object store, key service and scanner wiring

**Status:** ready-for-agent

- [ ] Flyway creates the document metadata table(s) (mfi_id, owner record, type, version, hash, size, uploaded by, retention class); `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-SHR-060: Given an upload for MFI A, when stored, then content is encrypted with MFI A's key, and the stored hash and size match the uploaded bytes
- [ ] FR-SHR-060: Given a document of MFI A, when MFI B requests it by id, then it is not found (cross-MFI isolation test), and decrypting with MFI B's key fails
- [ ] FR-SHR-060: Given an existing document, when a new version is uploaded, then the version increments and earlier versions stay retrievable and unchanged (documents are never overwritten or deleted in place)
- [ ] Retention class is one of the NFR-RET-001 classes, with durations taken from configuration or the rule engine (rule key and version recorded), not hard-coded
- [ ] Upload is a POST requiring `Idempotency-Key`; a replay returns the same document reference
- [ ] Metadata row, audit record (audit_outbox) and any outbox row are saved in the same transaction; an orphaned object without metadata is cleaned up or never referenced
- [ ] Tests named after FR-SHR-060; ≥90 % line coverage on the service package
- [ ] Open question: retention class vocabulary and which document types map to which class (NFR-RET-001 values pending counsel, OI-06)
