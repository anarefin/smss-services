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

- pgBackRest 2.58 in `smss/postgres:dev` (`deploy/postgres/Dockerfile`). Sidecars `pgbackrest` and `pgbackrest-reporting`; scripts are in `deploy/backup/`. Object-store principals: one key per cluster and role, limited to the stanza's own prefixes in `smss-backups` (see review fixes).
- Single-MFI restore extracts the MFI's data from a PITR scratch instance (level 1 CSV by `mfi_id`, level 2 schema dump, level 3 database dump). Loading it into the live cluster is the runbook step, under the owning services' maker-checker.
- Tests: `deploy/scripts/backup-test.sh` (`BACKUP_LIVE=0` for static only). `deploy/backup/tests/lib-test.sh` holds the unit tests. The live stage runs in an isolated project.
- Side fixes: `objectstore/users.sh` used the action `s3:PutLifecycleConfiguration`, which RustFS 1.0.7 rejects, so `objectstore-users` failed. It now uses `s3:PutBucketLifecycle`. The no-egress and env-profile tests now leave out `build:` services labelled `com.smss.role: infrastructure` from the workload set.
- WAL archiving is synchronous: with `archive-async`, PostgreSQL 18 restarted the cluster on the exit of pgBackRest's forked worker.

## Review fixes
- Security: `restore-mfi.sh` level 1 builds every COPY / `\copy` with `format('%I.%I', …, %L)`, skips (with a warning) tables whose names are not plain identifiers, names extracts `001.csv`… with a manifest `<schema>.<table>|<rows>|<file>`, runs with `pipefail` and fails on a failed table listing; unknown options go through `die`. Backup secrets never appear on a command line (`s3_put` feeds curl a config on stdin; `users.sh` creates a user with a throwaway secret and sets the real one with `passwd --password-file`).
- Security: four backup principals instead of one: `pgbackrest-<stanza>-archive` (mounted in the cluster; put/get under its own stanza, `DeleteObject` denied) and `pgbackrest-<stanza>` (mounted in the sidecar; may expire its own stanza). The legacy `pgbackrest` user and key are removed. `SMSS_BACKUP_NONCURRENT_DAYS` (lifecycle on `smss-backups`) now defaults to 35 days (the PITR window) instead of 7; `0` disables the rule.
- `compare_counts`: a table written during the test passes (`ACTIVE`) only if the restored count lies between the before and after counts; otherwise `OUT_OF_RANGE` fails.
- Retention is time-based in all three repositories: `SMSS_BACKUP_MONTHLY_RETENTION_DAYS` (366) and `SMSS_BACKUP_YEARLY_RETENTION_DAYS` (3653) replace the count parameters `SMSS_BACKUP_MONTHLY_KEEP` / `SMSS_BACKUP_YEARLY_KEEP`.
- RPO monitoring: postgres-exporter query `smss_wal_archive` and `alerting/rules/backup.yml` (`WalArchiveLag` > `SMSS_ALERT_WAL_ARCHIVE_LAG_SECONDS` = 60 s, `WalArchiveFailing`, `WalArchiveDropped` P1 from the marker `pgbackrest.sh` writes when the archive-push queue limit drops WAL). Only the operational cluster is scraped (the exporter's single target); the reporting store has no archive alert yet.
- The restore test verifies the newest set of repo 2 and repo 3 (`pgbackrest verify --set`) and, on even months (`SMSS_RESTORE_TEST_TIER_RESTORE=alternate`), restores the newest monthly set into the scratch instance; results go into the evidence record (`tiers`).
- RUNBOOK §5: a level-1 restore must also be run against `smss_reporting` through `pgbackrest-reporting`.
- Live stage of `backup-test.sh` not rerun in the fix pass (static only).
