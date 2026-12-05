# Recovery runbook: PostgreSQL backups, point-in-time recovery and full-stack restore

Owner: platform-compose (#06). Requirements: NFR-AVL-003 (RPO), NFR-AVL-004 (RTO), NFR-AVL-005 (drills),
NFR-AVL-006 (backups), NFR-AVL-007 (zero loss of confirmed money events). Decision D-14 limits what this
Compose edition builds. Drill evidence goes into `evidence-pack-template.md`.

All commands run from the repository root. `DC` stands for `docker compose -f deploy/docker-compose.yml`.

## 1. Targets and what this edition carries

| Target | Value | Parameter (OI-23, `profiles/<env>.env`) | Built in Compose |
|---|---|---|---|
| RPO (NFR-AVL-003) | 5 minutes [Default] | `SMSS_BACKUP_RPO_SECONDS=300` | Yes. WAL is archived continuously. `archive_timeout` forces a segment switch every `SMSS_BACKUP_ARCHIVE_TIMEOUT=240` s, so a quiet database still archives within the RPO |
| RTO (NFR-AVL-004) | 4 hours [Default] to full service | `SMSS_RTO_TARGET_SECONDS=14400` | Measured: the restore test records its elapsed time against it, and §4 is timed step by step. Recovery "at the DR site" is a production target (D-14) |
| Daily full + continuous WAL (NFR-AVL-006) | daily at 01:00 EAT | `SMSS_BACKUP_DAILY_CRON` | Yes, repo 1 `s3://smss-backups/daily` |
| Point-in-time window | 35 days | `SMSS_BACKUP_PITR_DAYS` | Yes, repo 1 time-based retention |
| Monthly backups | kept 12 months | `SMSS_BACKUP_MONTHLY_RETENTION_DAYS` (366 days), `SMSS_BACKUP_MONTHLY_CRON` | Yes, repo 2 `/monthly` |
| Yearly backups | kept 10 years | `SMSS_BACKUP_YEARLY_RETENTION_DAYS` (3653 days), `SMSS_BACKUP_YEARLY_CRON` | Yes, repo 3 `/yearly` |
| Restore test | monthly | `SMSS_RESTORE_TEST_CRON` (day 2, 03:00 EAT) | Yes, automated, with an evidence record |
| DR drills (NFR-AVL-005) | twice a year | none | Restore drill on the Compose stack (§4) with the evidence pack. Failover to a DR site is a production target (D-14) |
| Zero loss of confirmed money events (NFR-AVL-007) | synchronous commit to a standby | none | **Not built: production target**, see §7 |

Both clusters are covered: the operational cluster `postgres` (stanza `smss`, which includes the shared `smss`
database, every level-3 `smss_mfi_*` database, `keycloak` and `temporal`) and the reporting store
`reporting-postgres` (stanza `smss-reporting`).

## 2. Where things are

| What | Where |
|---|---|
| pgBackRest repositories | `s3://smss-backups/{daily,monthly,yearly}/` on the Compose object store (RustFS, S3 API). Configuration: `x-pgbackrest-env` in `docker-compose.yml` |
| Object-store principals | `pgbackrest-smss`, `pgbackrest-smss-archive`, `pgbackrest-smss-reporting`, `pgbackrest-smss-reporting-archive`, policies `smss-<principal>-s3` (`objectstore/users.sh`): only their own stanza's prefixes in `smss-backups`. Secrets in the `objectstore-creds` volume (`backup/<principal>/secret`), read by `backup/pgbackrest.sh` and never placed in an environment or on a command line |
| Sidecars | `pgbackrest` (stanza `smss`) and `pgbackrest-reporting` (stanza `smss-reporting`). Their schedule is in the container log at start |
| Evidence | `/var/lib/smss-backup/evidence/` in each sidecar (volumes `backup-work`, `backup-work-reporting`): `restore-test-<stanza>-<ts>.json` and `backups.log`. The restore-test records are also in `s3://smss-backups/evidence/restore-test/<stanza>/` |
| Single-MFI extracts | `/var/lib/smss-backup/mfi-restore/` and `s3://smss-backups/mfi-restore/<stanza>/` |

Expired backups remain as noncurrent object versions for `SMSS_BACKUP_NONCURRENT_DAYS` (35 days [Default], the
PITR window, so a wrong or malicious expire is caught by the monthly restore test while it can still be undone).
After that the bucket lifecycle rule (`objectstore/bootstrap.sh`) removes them; `0` keeps every version for ever.

Object-store keys (one per cluster and role, `objectstore/users.sh`): the clusters push WAL with
`pgbackrest-<stanza>-archive` (put/get under their own stanza, no delete); the sidecars use `pgbackrest-<stanza>`
(backup, expire, restore of their own stanza, own evidence and single-MFI extracts). Each
container mounts only its own secret (`objectstore-creds` subpath `backup/<principal>`).

## 3. Routine checks

```bash
DC exec -u postgres pgbackrest sh /opt/smss-backup/pgbackrest.sh info               # backups and WAL range per repo
DC exec -u postgres pgbackrest sh /opt/smss-backup/pgbackrest.sh check              # archiving works end to end
DC exec -u postgres pgbackrest sh /opt/smss-backup/backup.sh daily                  # ad-hoc full (also: monthly, yearly)
DC exec -u postgres pgbackrest sh /opt/smss-backup/restore-test.sh                  # restore test now (exit 0 = PASS)
DC exec pgbackrest sh -c 'ls -t /var/lib/smss-backup/evidence/'                     # evidence records
```
For the reporting store, replace `pgbackrest` with `pgbackrest-reporting`.

**Restore test** (`restore-test.sh`, monthly): it counts the rows of every permanent table in every database,
creates a named restore point and counts again. It then restores the latest daily backup plus WAL up to that
point into a scratch instance inside the sidecar, counts the rows there and compares the two. Each table is
`MATCH`; or `ACTIVE`, meaning it was written during the test window and the restored count lies between the
counts before and after the restore point, which is reported but does not fail the test; or `OUT_OF_RANGE`
(written during the window but restored outside that range, e.g. empty), `MISMATCH` / `MISSING`, which fail it.
The test then checks the monthly and yearly tiers cheaply: `pgbackrest verify` of the newest set in repo 2 and
repo 3, and on even months (`SMSS_RESTORE_TEST_TIER_RESTORE=alternate`; `always` / `never`) a scratch restore of
the newest monthly set. A tier with no backup yet is `EMPTY` (not a failure); a failed verify or restore fails
the test. The evidence record holds the result, every table, the tier checks (`tiers`), the backup
set, the start and finish times, `elapsed_seconds`, `rto_target_seconds` and `within_rto`. If a test fails,
treat it as a P2 incident: keep the record, run `pgbackrest.sh check` and `info`, and rerun the test once the
cause is fixed.

## 4. Full-stack recovery (timed against the 4-hour RTO)

Use this when the operational cluster is lost or corrupt, or to recover to a point in time before a bad change.
Start a clock when the incident is declared (T0) and record each step's start and end in the timing sheet
(§4.1). The elapsed time from T0 to step 9 is the measured RTO.

1. **Declare and freeze.** Record T0. Stop every workload so nothing writes:
   `DC stop $(grep -v '^#' deploy/bootstrap/services.list | tr '\n' ' ')`.
2. **Check the object store.** `DC up -d objectstore` and make sure `s3://smss-backups` lists the repositories.
   In this edition the object store shares the Compose host. Losing the host means losing the backups, which
   is the D-14 limit; production copies the bucket off site.
3. **Choose the target.** Use the latest archived WAL (default), a time
   (`--type=time --target='2026-12-01 10:00:00+03'`, within the 35-day window) or a restore point
   (`--type=name --target=<name>`). `pgbackrest.sh info` shows the WAL range.
4. **Stop the cluster and its sidecar.** `DC stop pgbackrest postgres`.
5. **Restore** into the existing data volume. `--delta` reuses the files that match.
   ```bash
   DC run --rm --no-deps -u postgres --entrypoint /opt/smss-backup/pgbackrest.sh postgres \
     restore --delta --target-action=promote --type=time "--target=2026-12-01 10:00:00+03"
   ```
   For the latest WAL, leave out `--type`, `--target` and `--target-action`.
   pgBackRest writes the `restore_command` (through `pgbackrest.sh`) and recovery starts on the next start.
6. **Start and verify.** Run `DC up -d postgres` and wait for `healthy`. Check
   `SELECT pg_is_in_recovery()` (it must be `f`) and spot-check row counts. Then run `DC up -d pgbackrest`:
   the sidecar checks archiving. Take a fresh full backup on the new timeline:
   `DC exec -u postgres pgbackrest sh /opt/smss-backup/backup.sh daily`.
7. **Reporting store**, if it is affected too: repeat steps 4–6 with `reporting-postgres` / `pgbackrest-reporting`,
   or rebuild it from the operational events (compliance-reporting owns that procedure).
8. **Bring up the rest.** Run `DC up -d`. Vault runs in dev mode and `vault-bootstrap` reloads it. Keycloak and
   Temporal keep their state in the restored cluster. Wait until every service is `healthy`, then run the
   acceptance check `deploy/scripts/stack-smoke-test.sh` (or its checks against the running project).
9. **Service restored.** Record the end time. Elapsed = end − T0. Compare it with `SMSS_RTO_TARGET_SECONDS`
   (4 hours [Default]), and record it in the evidence pack.

Data written after the recovery target is lost by design, so a point-in-time restore moves the platform back.
Tell the service owners the target time. They reconcile from provider-side records (payment-tracker,
exceptions-recon) under maker-checker; financial records are never edited in place.

### 4.1 Timing sheet

| Step | Started (EAT) | Finished (EAT) | Elapsed | Notes |
|---|---|---|---|---|
| 1 Declare and freeze (T0) | | | | |
| 2 Object store checked | | | | |
| 3 Target chosen | | | | |
| 4–5 Restore operational cluster | | | | backup set, WAL replayed |
| 6 Verified, new full backup | | | | |
| 7 Reporting store | | | | |
| 8 Stack healthy, smoke test | | | | |
| 9 Service restored | | | **total vs 4 h RTO** | within RTO yes / no |

## 5. Single-MFI restore (tenancy levels 1–3, SHARED-CORE §5.2)

`restore-mfi.sh` restores the whole cluster to the target (PITR) into a scratch instance and extracts only the
MFI's data. It never writes to the live cluster. Add `--plan` to see the steps first.

```bash
X="DC exec -u postgres pgbackrest sh /opt/smss-backup/restore-mfi.sh"
$X --level 1 --mfi <mfi_id> [--db smss] [--target-time '2026-12-01 10:00:00+03']   # logical restore by mfi_id
$X --level 2 --schema <schema>[,<schema>] [--db smss] [--target-time ...]            # schema restore
$X --level 3 --db smss_mfi_<code> [--target-time ...]                                # database restore
```

**Level 1 also covers the reporting store.** An MFI's rows live in the operational cluster *and* in
`smss_reporting` (stanza `smss-reporting`, a separate cluster with its own backups). A level-1 restore is
complete only when it is run against both, to the same target time, through the reporting sidecar:

```bash
DC exec -u postgres pgbackrest-reporting sh /opt/smss-backup/restore-mfi.sh \
  --level 1 --mfi <mfi_id> --db smss_reporting [--target-time '2026-12-01 10:00:00+03']
```
compliance-reporting owns that data and loads it back (or rebuilds it from the operational events) under its
own maker-checker. Levels 2 and 3 concern the operational cluster only.

| Level | Output | Loading it back (after the owning services' maker-checker approval) |
|---|---|---|
| 1 | `001.csv`, `002.csv`, … one per table with an `mfi_id` column; `manifest` (`<schema>.<table>\|<rows>\|<file>`); `load.sql` (`\copy` statements built with `format('%I.%I')`). A table whose schema or name is not a plain lower-case identifier is skipped with a warning | Load into a staging database (`createdb smss_restore_<ts>`, schema-only `pg_dump` of the live tables, then `psql -f load.sql` from the extract directory). Each owning service then reverses and replaces its records through its own API. No one writes another service's schema |
| 2 | `schemas.dump` (`pg_dump -Fc`) | `pg_restore -d smss_restore_<ts> schemas.dump`, verify row counts and control totals, then follow the FR-PLT-013 move workflow: freeze, copy, verify, switch the tenant directory, unfreeze |
| 3 | `<db>.dump` (`pg_dump -Fc`) | `createdb smss_mfi_<code>_restored`, then `pg_restore -d smss_mfi_<code>_restored <db>.dump`, verify, and switch the MFI's tenant-directory entry (institution-iam) to the restored database. Alternative for the whole database in place: `pgbackrest.sh restore --db-include=smss_mfi_<code>` into a scratch cluster |

Every extract carries `restore.info`, which records the level, MFI, target, backup set and
`provider_mode=SIMULATED`.

## 6. Drills (NFR-AVL-005)

Twice a year, run §4 against a pre-production copy, or against the dev stack with synthetic data, and fill in
`evidence-pack-template.md`: one copy for the Bank of Tanzania and one per MFI board, the latter listing that
MFI's single-MFI restore (§5). Attach the latest monthly restore-test evidence records. A failover to a DR site
cannot be drilled in this edition (D-14).

## 7. NFR-AVL-007: zero loss of confirmed money events (production target)

NFR-AVL-007 requires that a receipt or payout settlement confirmed to a user or provider survives any
single-site failure, through **synchronous commit to a standby in the primary DC**. D-14 runs one PostgreSQL
instance with no Patroni HA and no standby, so this edition **does not build it**. It is recorded as a
**production target**, and the go-live evidence pack must say so.

- What this edition gives: WAL archived within the 5-minute RPO, so a lost cluster loses at most the last ≤ 5
  minutes of committed transactions, including confirmed money events. Provider-side records (payment-tracker,
  exceptions-recon reconciliation) are the compensating control for that window.
- Production design (not built): a Patroni-managed standby in the primary DC with
  `synchronous_commit = on` (or `remote_apply`) and `synchronous_standby_names = 'ANY 1 (...)'`, so a commit is
  acknowledged only after the standby holds it; plus asynchronous streaming to the DR site for NFR-AVL-004.
- Open question for go-live (ticket platform-compose#06): confirm that documenting NFR-AVL-007 as a production
  target is acceptable go-live evidence. The developer decision for this edition is that it is.
