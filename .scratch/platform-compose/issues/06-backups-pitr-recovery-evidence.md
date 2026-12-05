# 06: Backups with point-in-time recovery, restore test and recovery evidence

**Requirements:** NFR-AVL-003, NFR-AVL-004, NFR-AVL-005, NFR-AVL-006, NFR-AVL-007

**What to build:** PostgreSQL (operational and reporting) is backed up to MinIO with daily full backups and continuous WAL archiving, with retention tiers and a monthly automated restore test that produces evidence. The RPO, RTO, DR-drill and zero-loss targets are recorded as targets that a Compose deployment can only partly carry (D-14): what Compose can do is built, the rest is documented as out of this edition.

**Blocked by:** #02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [ ] Daily full backup plus continuous WAL archiving to MinIO; point-in-time restore possible across 35 days; monthly backups kept 12 months and yearly backups 10 years (NFR-AVL-006); retention values configurable.
- [ ] WAL archiving interval keeps data loss within the 5-minute RPO [Default] (NFR-AVL-003, OI-23), configurable.
- [ ] A scheduled monthly restore test restores into a scratch instance, checks row counts and produces an evidence record (NFR-AVL-006).
- [ ] Single-MFI restore is possible for each tenancy level: logical restore by mfi_id (level 1), schema restore (level 2), database restore (level 3).
- [ ] A recovery runbook documents restoring the full stack and measures elapsed time against the 4-hour RTO [Default] (NFR-AVL-004).
- [ ] A drill evidence-pack template exists for BoT and each MFI's board (NFR-AVL-005); the DR site itself is out of this edition (D-14).
- [ ] Open question: NFR-AVL-007 requires synchronous commit to a standby, which D-14 excludes from this edition; confirm that documenting it as a production target is acceptable for go-live evidence.
