# documents – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** S3-compatible document store with per-MFI keys, metadata, virus scanning, image compression, and versioned bilingual PDF/A template rendering (KFS, agreement, notices, statements, certificates).

---

### 13.5 Documents (call)

- **FR-SHR-060** Document store on S3-compatible object storage in the
  Tanzanian data centres, encrypted with per-MFI keys. Metadata: mfi_id,
  owner record, type, version, hash, size, uploaded by, retention class.

- **FR-SHR-061** Template rendering (KFS, agreement, guarantor
  disclosure, refusal letter, notices, statements, settlement
  declaration, opening-balance certificate) from versioned templates in
  English and Kiswahili, to PDF/A.

- **FR-SHR-062** Virus scan on upload (self-hosted engine; signature
  updates loaded from an internal mirror); images compressed to max 1
  MB; PDFs up to 20 MB.
