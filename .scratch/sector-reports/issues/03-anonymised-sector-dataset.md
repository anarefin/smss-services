# 03: Anonymised sector dataset

**Requirements:** FR-SHR-111

**What to build:** A monthly build turns MFI-partitioned reporting-store facts into a separate anonymised sector schema: no names, phone numbers or NIDA numbers, member keys replaced by per-MFI salted hashes, and cells with fewer than 5 records suppressed. This is the only data later indicators read.

**Blocked by:** #02 Service skeleton with tenant context and read access to the reporting store

**Status:** ready-for-agent

- [ ] FR-SHR-111: sector schema contains no name, phone or NIDA column; a test scans the schema and sample rows for these fields
- [ ] Member keys replaced by salted hashes with a separate salt per MFI held in Vault; the same member in two MFIs produces unrelated hashes; salts never stored in the dataset
- [ ] Any cell with fewer than 5 records is suppressed (threshold read from the rule engine with rule key and version recorded on the build)
- [ ] Build is idempotent per month and records its cutoff and source fact versions
- [ ] The sector dataset is a registered global table set (G1) holding only anonymised, salted-hash MFI keys; read only by the sector-reader role.
- [ ] Tests named after FR-SHR-111; ≥90 % line coverage on the service package
