# 06: Backups with point-in-time recovery, restore test and recovery evidence

**Requirements:** NFR-AVL-003, NFR-AVL-004, NFR-AVL-005, NFR-AVL-006, NFR-AVL-007

**What to build:** PostgreSQL (operational and reporting) is backed up to MinIO with daily full backups and continuous WAL archiving, with retention tiers and a monthly automated restore test that produces evidence. The RPO, RTO, DR-drill and zero-loss targets are recorded as targets that a Compose deployment can only partly carry (D-14): what Compose can do is built, the rest is documented as out of this edition.

**Blocked by:** #02 Compose infrastructure stack with health checks and per-service entry template

**Status:** done

- [x] Daily full backup plus continuous WAL archiving to MinIO; point-in-time restore possible across 35 days; monthly backups kept 12 months and yearly backups 10 years (NFR-AVL-006); retention values configurable.
- [x] WAL archiving interval keeps data loss within the 5-minute RPO [Default] (NFR-AVL-003, OI-23), configurable.
- [x] A scheduled monthly restore test restores into a scratch instance, checks row counts and produces an evidence record (NFR-AVL-006).
- [x] Single-MFI restore is possible for each tenancy level: logical restore by mfi_id (level 1), schema restore (level 2), database restore (level 3).
- [x] A recovery runbook documents restoring the full stack and measures elapsed time against the 4-hour RTO [Default] (NFR-AVL-004).
- [x] A drill evidence-pack template exists for BoT and each MFI's board (NFR-AVL-005); the DR site itself is out of this edition (D-14).
- [x] Open question: NFR-AVL-007 requires synchronous commit to a standby, which D-14 excludes from this edition; confirm that documenting it as a production target is acceptable for go-live evidence.
  **Developer decision:** yes. NFR-AVL-007 is recorded as a production target excluded by D-14 in `deploy/backup/RUNBOOK.md` §7 and in the box at the top of `deploy/backup/evidence-pack-template.md`. This edition carries the 5-minute RPO; provider-side reconciliation is the compensating control.

## Implementation notes

- pgBackRest 2.58 in `smss/postgres:dev` (`deploy/postgres/Dockerfile`). Sidecars `pgbackrest` and `pgbackrest-reporting`; scripts are in `deploy/backup/`. The object-store principal `pgbackrest` is limited to `smss-backups`.
- Single-MFI restore extracts the MFI's data from a PITR scratch instance (level 1 CSV by `mfi_id`, level 2 schema dump, level 3 database dump). Loading it into the live cluster is the runbook step, under the owning services' maker-checker.
- Tests: `deploy/scripts/backup-test.sh` (`BACKUP_LIVE=0` for static only). `deploy/backup/tests/lib-test.sh` holds the unit tests. The live stage runs in an isolated project.
- Side fixes: `objectstore/users.sh` used the action `s3:PutLifecycleConfiguration`, which RustFS 1.0.7 rejects, so `objectstore-users` failed. It now uses `s3:PutBucketLifecycle`. The no-egress and env-profile tests now leave out `build:` services labelled `com.smss.role: infrastructure` from the workload set.
- WAL archiving is synchronous: with `archive-async`, PostgreSQL 18 restarted the cluster on the exit of pgBackRest's forked worker.
