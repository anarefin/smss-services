# Recovery drill evidence pack: template

NFR-AVL-005: drill twice a year, with an evidence pack for the Bank of Tanzania (BoT) and for each MFI's board.
Copy this file for each drill. Fill one **BoT pack** (sections 1–6 and 8) and one **board pack per MFI**
(sections 1–3 and 5–8, plus that MFI's line in section 4). Procedure: `RUNBOOK.md` §4 (full stack) and §5
(single MFI). Owner: platform operations. Keep it with the drill's evidence records.

> **Edition limit (D-14).** This edition runs on one Docker Compose host. It has no DR site, no Patroni HA and
> no standby. The drill is a restore drill on the Compose stack; failover to a DR site is a production target
> and is not demonstrated here. NFR-AVL-007 (synchronous commit to a standby, zero loss of confirmed money
> events) is a **production target**, not built in this edition (RUNBOOK.md §7). All provider records in the
> drill are simulated (`provider_mode = SIMULATED`).

## 1. Drill identification

| Field | Value |
|---|---|
| Drill ID / date | |
| Drill number this year | 1 / 2 |
| Environment and profile | e.g. preprod (`profiles/preprod.env`) |
| Scenario | e.g. loss of the operational cluster; point-in-time recovery to before a bad change |
| Drill lead / participants | |
| Recipients | Bank of Tanzania / Board of MFI: ______ |

## 2. Targets and parameters in force

| Target | Required | Parameter value at drill time |
|---|---|---|
| RPO (NFR-AVL-003) | 5 minutes [Default] | `SMSS_BACKUP_RPO_SECONDS` = ; `SMSS_BACKUP_ARCHIVE_TIMEOUT` = |
| RTO (NFR-AVL-004) | 4 hours [Default] | `SMSS_RTO_TARGET_SECONDS` = |
| Point-in-time window (NFR-AVL-006) | 35 days | `SMSS_BACKUP_PITR_DAYS` = |
| Monthly / yearly retention | 12 months / 10 years | `SMSS_BACKUP_MONTHLY_RETENTION_DAYS` = ; `SMSS_BACKUP_YEARLY_RETENTION_DAYS` = |
| Zero loss of confirmed money events (NFR-AVL-007) | synchronous commit to a standby | production target, not built (D-14) |

## 3. Results

| Measure | Result | Within target? |
|---|---|---|
| Recovery target (time / restore point) | | |
| Last archived WAL before the incident, and the data-loss window (RPO achieved) | | ≤ RPO: yes / no |
| Total elapsed, declaration (T0) to service restored (RTO achieved) | | ≤ 4 h: yes / no |
| Backup set restored (pgBackRest label) | | |
| Row counts / control totals verified | | |
| Stack acceptance check after recovery (`stack-smoke-test.sh`) | | |

Attach the timing sheet (RUNBOOK.md §4.1), filled in step by step.

## 4. Single-MFI restore (one line per MFI in this pack)

| MFI | Tenancy level | Restore performed (`restore-mfi.sh` level, target) | Extract verified (manifest rows / dump) | Result |
|---|---|---|---|---|
| | 1 / 2 / 3 | | | |

## 5. Backup and restore-test record since the last drill

| Month | Daily fulls present (`pgbackrest.sh info`) | Monthly restore test: evidence record (`s3://smss-backups/evidence/restore-test/...`) | Result | Elapsed vs RTO |
|---|---|---|---|---|
| | | | PASS / FAIL | |

## 6. Findings and actions

| # | Finding | Severity | Action | Owner | Due |
|---|---|---|---|---|---|
| | | | | | |

## 7. Statement for the MFI board

Describe in plain terms what was tested for this MFI and what the measured RPO and RTO mean for its data. List
the limits of this edition from the box at the top: no DR site, and NFR-AVL-007 is a production target.

## 8. Sign-off

| Role | Name | Signature | Date |
|---|---|---|---|
| Drill lead (platform operations) | | | |
| SSE / IT risk | | | |
| MFI representative (board pack) | | | |
| Compliance (BoT pack) | | | |
