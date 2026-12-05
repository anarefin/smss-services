# 04: Virus scan, image compression and size limits on upload

**Requirements:** FR-SHR-062

**What to build:** Every upload is scanned by the self-hosted virus scanner before it is stored. Infected files are refused and never stored. Images are compressed so that none is stored above 1 MB, and PDFs over 20 MB are refused. The scanner's signatures come only from the internal mirror. A demo uploads an EICAR test file (refused), a large photo (stored at 1 MB or less) and a 21 MB PDF (refused).

**Blocked by:** #03 Encrypted document store with metadata and versions

**Status:** ready-for-agent

- [ ] FR-SHR-062: Given an upload containing a known test signature, when scanned, then it is refused with problem+json (stable code), nothing is stored, and an operational `exception.Raised` and audit record are written
- [ ] FR-SHR-062: Given the scanner is unavailable, when a file is uploaded, then the upload is refused (fail closed), never stored unscanned
- [ ] FR-SHR-062: Given an image over 1 MB, when uploaded, then the stored image is at most 1 MB and the metadata size and hash describe the stored bytes
- [ ] FR-SHR-062: Given a PDF over 20 MB, when uploaded, then it is refused with problem+json (stable code); a PDF of 20 MB or less is stored
- [ ] Size limits (1 MB image, 20 MB PDF) are configurable parameters, not hard-coded
- [ ] Scanner signature updates are loaded from the internal mirror only (no egress, INT-005)
- [ ] Tests named after FR-SHR-062; ≥90 % line coverage on the service package
- [ ] Open question: what happens when an image cannot be compressed under 1 MB at acceptable legibility (refuse or store at best effort)
- [ ] Open question: allowed file types and size limits for files that are neither images nor PDFs (e.g. MT940/CSV/XLSX statements, return files)
