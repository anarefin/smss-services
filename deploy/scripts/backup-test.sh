#!/usr/bin/env bash
# platform-compose#06 – PostgreSQL backups with point-in-time recovery, restore test and recovery evidence
# (NFR-AVL-003, NFR-AVL-004, NFR-AVL-005, NFR-AVL-006, NFR-AVL-007).
#
# Static stage (seconds; needs docker compose for `config`, python3, sh):
#   - backup/lib.sh unit tests (parameters, schedule, row-count comparison, evidence record);
#   - the resolved Compose model: WAL archiving in both clusters, three object-store repositories with the
#     retention tiers, parameters configurable and equal to lib.sh defaults, one sidecar per cluster, network,
#     memory and secret hygiene, the backup principal's object-store policy;
#   - restore-mfi.sh plans for tenancy levels 1-3 and its input checks; runbook and evidence-pack contents.
# Live stage (BACKUP_LIVE=1, default; ~3 min, < 1.5 GB): an isolated Compose project (`smss-backup`, shifted
#   host ports, removed afterwards) with PostgreSQL, the reporting store, the object store and both sidecars:
#   first full backup on start, monthly and yearly tiers, the monthly restore test of both clusters (PASS +
#   evidence in the bucket), a point-in-time level-1 restore of rows deleted after the target time, and the
#   level-2 and level-3 extracts.
#
#   deploy/scripts/backup-test.sh                  # static + live
#   BACKUP_LIVE=0 deploy/scripts/backup-test.sh    # static only
#   BACKUP_KEEP=1 ...                              # leave the live project running
# The live stage builds smss/postgres:dev (deploy/postgres/Dockerfile) if missing. It never touches the `smss`
# project. Exit code 0 = pass.
set -uo pipefail
HERE=$(cd "$(dirname "$0")/.." && pwd)
B="$HERE/backup"
PROJECT="${BACKUP_PROJECT:-smss-backup}"
LIVE="${BACKUP_LIVE:-1}"
PASS=0; FAIL=0
ok()  { echo "PASS $1"; PASS=$((PASS+1)); }
bad() { echo "FAIL $1${2:+ — $2}"; FAIL=$((FAIL+1)); [ -n "${3:-}" ] && printf '%s\n' "$3" | sed 's/^/     /' | tail -25; }
expect() { local name="$1"; shift; local out; if out=$("$@" 2>&1); then ok "$name"; else bad "$name" "" "$out"; fi; }
WORK=$(mktemp -d "${TMPDIR:-/tmp}/smss-backup-test.XXXXXX")
[ "$PROJECT" = smss ] && { echo "refusing to run against the smss project"; exit 2; }
export POSTGRES_HOST_PORT=35432 REPORTING_PG_HOST_PORT=35433 S3_HOST_PORT=39000 S3_CONSOLE_HOST_PORT=39001
DC=(docker compose -p "$PROJECT" -f "$HERE/docker-compose.yml")
cleanup() {
  [ "$LIVE" = 1 ] && [ "${BACKUP_KEEP:-0}" != 1 ] && "${DC[@]}" down -v --remove-orphans >/dev/null 2>&1
  rm -rf "$WORK"
}
trap cleanup EXIT

# model <file> [VAR=value ...]: resolved Compose model as JSON, with only the given backup variables set
model() {
  local out="$1"; shift
  env $(env | grep -oE '^SMSS_(BACKUP|RESTORE|RTO)[A-Z_]*' | sed 's/^/-u /') "$@" \
    docker compose -f "$HERE/docker-compose.yml" config --format json > "$out"
}
# q <model> <python expression over m (services)>: prints the value
q() { python3 -c "import json,sys; m=json.load(open(sys.argv[1]))['services']; print($2)" "$1"; }

echo "== static: lib.sh unit tests"
expect "NFR_AVL_003/004/006 backup/lib.sh unit tests" sh "$B/tests/lib-test.sh"
for f in "$B"/*.sh "$HERE/objectstore/users.sh" "$HERE/objectstore/bootstrap.sh" "$HERE/bootstrap/credentials-init.sh"; do
  expect "shell syntax $(basename "$f")" sh -n "$f"
done

echo "== static: Compose model"
model "$WORK/m.json" || { bad "docker compose config"; exit 1; }
M="$WORK/m.json"
for c in postgres reporting-postgres; do
  cmd=$(q "$M" "' '.join(m['$c']['command'])")
  if [[ "$cmd" == *"archive_mode=on"* && "$cmd" == *"archive_command=/opt/smss-backup/pgbackrest.sh archive-push %p"* ]]; then
    ok "NFR_AVL_006 $c archives WAL continuously through pgBackRest"
  else bad "NFR_AVL_006 $c archives WAL continuously through pgBackRest" "$cmd"; fi
  [ "$(q "$M" "m['$c']['image']")" = smss/postgres:dev ] && [ "$(q "$M" "m['$c']['build']['context'].endswith('postgres')")" = True ] \
    && ok "NFR_AVL_006 $c runs the PostgreSQL + pgBackRest image" || bad "NFR_AVL_006 $c runs the PostgreSQL + pgBackRest image"
  [[ "$cmd" == *"archive_timeout=240"* ]] && ok "NFR_AVL_003 $c forces a WAL switch every 240 s (< 300 s RPO)" \
    || bad "NFR_AVL_003 $c forces a WAL switch every 240 s (< 300 s RPO)" "$cmd"
done
grep -q 'pgbackrest' "$HERE/postgres/Dockerfile" && ok "NFR_AVL_006 image installs pgBackRest" || bad "NFR_AVL_006 image installs pgBackRest"

E="m['pgbackrest']['environment']"
for r in 1 2 3; do
  v=$(q "$M" "($E['PGBACKREST_REPO${r}_TYPE'], $E['PGBACKREST_REPO${r}_S3_BUCKET'], $E['PGBACKREST_REPO${r}_S3_ENDPOINT'])")
  [ "$v" = "('s3', 'smss-backups', 'http://objectstore')" ] && ok "NFR_AVL_006 repo $r is s3://smss-backups on the Compose object store" \
    || bad "NFR_AVL_006 repo $r is s3://smss-backups on the Compose object store" "$v"
done
npaths=$(q "$M" "len(set([$E['PGBACKREST_REPO1_PATH'], $E['PGBACKREST_REPO2_PATH'], $E['PGBACKREST_REPO3_PATH']]))")
[ "$npaths" = 3 ] \
  && ok "NFR_AVL_006 daily, monthly and yearly tiers have separate repositories" || bad "NFR_AVL_006 daily, monthly and yearly tiers have separate repositories"
v=$(q "$M" "($E['PGBACKREST_REPO1_RETENTION_FULL_TYPE'], $E['PGBACKREST_REPO1_RETENTION_FULL'])")
[ "$v" = "('time', '35')" ] && ok "NFR_AVL_006 daily repo keeps 35 days of point-in-time recovery" || bad "NFR_AVL_006 daily repo keeps 35 days of point-in-time recovery" "$v"
v=$(q "$M" "($E['PGBACKREST_REPO2_RETENTION_FULL_TYPE'], int($E['PGBACKREST_REPO2_RETENTION_FULL']) >= 365)")
[ "$v" = "('time', True)" ] && ok "NFR_AVL_006 monthly backups kept 12 months (time-based, >= 365 days)" || bad "NFR_AVL_006 monthly backups kept 12 months (time-based, >= 365 days)" "$v"
v=$(q "$M" "($E['PGBACKREST_REPO3_RETENTION_FULL_TYPE'], int($E['PGBACKREST_REPO3_RETENTION_FULL']) >= 3652)")
[ "$v" = "('time', True)" ] && ok "NFR_AVL_006 yearly backups kept 10 years (time-based, >= 3652 days)" || bad "NFR_AVL_006 yearly backups kept 10 years (time-based, >= 3652 days)" "$v"

model "$WORK/m2.json" SMSS_BACKUP_PITR_DAYS=40 SMSS_BACKUP_MONTHLY_RETENTION_DAYS=731 SMSS_BACKUP_YEARLY_RETENTION_DAYS=2557 SMSS_BACKUP_ARCHIVE_TIMEOUT=60 SMSS_RESTORE_TEST_CRON="15 4 3 * *"
v=$(q "$WORK/m2.json" "($E['PGBACKREST_REPO1_RETENTION_FULL'], $E['PGBACKREST_REPO2_RETENTION_FULL'], $E['PGBACKREST_REPO3_RETENTION_FULL'], m['pgbackrest']['environment']['SMSS_RESTORE_TEST_CRON'])")
[ "$v" = "('40', '731', '2557', '15 4 3 * *')" ] && ok "NFR_AVL_006 retention values and restore-test schedule are configurable" \
  || bad "NFR_AVL_006 retention values and restore-test schedule are configurable" "$v"
[[ "$(q "$WORK/m2.json" "' '.join(m['postgres']['command'])")" == *"archive_timeout=60"* ]] \
  && ok "NFR_AVL_003 WAL archiving interval is configurable (OI-23)" || bad "NFR_AVL_003 WAL archiving interval is configurable (OI-23)"

# Compose defaults must equal lib.sh's, or the sidecar and the model would disagree
mism=""
for n in SMSS_BACKUP_RPO_SECONDS SMSS_BACKUP_ARCHIVE_TIMEOUT SMSS_BACKUP_PITR_DAYS SMSS_BACKUP_MONTHLY_RETENTION_DAYS SMSS_BACKUP_YEARLY_RETENTION_DAYS \
         SMSS_BACKUP_DAILY_CRON SMSS_BACKUP_MONTHLY_CRON SMSS_BACKUP_YEARLY_CRON SMSS_RESTORE_TEST_CRON SMSS_RTO_TARGET_SECONDS \
         SMSS_RESTORE_TEST_TIER_RESTORE; do
  want=$(env -u "$n" sh -c ". '$B/lib.sh'; param $n")
  got=$(q "$M" "m['pgbackrest']['environment']['$n']")
  [ "$want" = "$got" ] || mism="$mism $n($got!=$want)"
done
[ -z "$mism" ] && ok "NFR_AVL_003/006 Compose defaults equal lib.sh [Default] values" || bad "NFR_AVL_003/006 Compose defaults equal lib.sh [Default] values" "$mism"

for s in pgbackrest:smss:postgres pgbackrest-reporting:smss-reporting:reporting-postgres; do
  IFS=: read -r svc stanza db <<<"$s"
  v=$(q "$M" "(m['$svc']['environment']['PGBACKREST_STANZA'], m['$db']['environment']['PGBACKREST_STANZA'])")
  [ "$v" = "('$stanza', '$stanza')" ] && ok "NFR_AVL_006 $svc backs up stanza $stanza of $db" || bad "NFR_AVL_006 $svc backs up stanza $stanza of $db" "$v"
  v=$(q "$M" "[v.get('read_only', False) for v in m['$svc']['volumes'] if v['target'] == '/var/lib/postgresql']")
  [ "$v" = "[True]" ] && ok "NFR_AVL_006 $svc reads the data directory read-only" || bad "NFR_AVL_006 $svc reads the data directory read-only" "$v"
  v=$(q "$M" "(sorted(m['$svc']['networks']), m['$svc'].get('ports'), bool(m['$svc'].get('mem_limit')))")
  [ "$v" = "(['smss-internal'], None, True)" ] && ok "INT-005 $svc: internal network only, no port, hard memory cap" || bad "INT-005 $svc: internal network only, no port, hard memory cap" "$v"
done
v=$(q "$M" "[s for s, d in m.items() for k in (d.get('environment') or {}) if 'SECRET' in k and k.startswith('PGBACKREST')]")
[ "$v" = "[]" ] && ok "security: no pgBackRest secret in any container environment" || bad "security: no pgBackRest secret in any container environment" "$v"
v=$(q "$M" "sorted((s, (v.get('volume') or {}).get('subpath'), d['environment'].get('SMSS_BACKUP_S3_KEY')) for s, d in m.items() for v in d.get('volumes', []) if v.get('source') == 'objectstore-creds' and ((v.get('volume') or {}).get('subpath') or '').startswith('backup'))")
want="[('pgbackrest', 'backup/pgbackrest-smss', 'pgbackrest-smss'), ('pgbackrest-reporting', 'backup/pgbackrest-smss-reporting', 'pgbackrest-smss-reporting'), ('postgres', 'backup/pgbackrest-smss-archive', 'pgbackrest-smss-archive'), ('reporting-postgres', 'backup/pgbackrest-smss-reporting-archive', 'pgbackrest-smss-reporting-archive')]"
[ "$v" = "$want" ] && ok "security: each cluster and sidecar mounts only its own backup key, and names it" \
  || bad "security: each cluster and sidecar mounts only its own backup key, and names it" "$v"
# policy_check <principal> <stanza> <may delete: True|False>
policy_check() {
  BUCKETS_FILE="$HERE/objectstore/service-buckets.list" sh "$HERE/objectstore/users.sh" --print-policy "$1" | python3 -c '
import json, sys
p = json.load(sys.stdin); stanza, may_delete = sys.argv[1], sys.argv[2] == "True"
allow = [s for s in p["Statement"] if s["Effect"] == "Allow"]
deny = {a for s in p["Statement"] if s["Effect"] == "Deny" for a in s["Action"]}
res = {r for s in allow for r in s["Resource"]}
objs = {r for s in allow for r in s["Resource"] if "/" in r}
errs = []
if not all(r == "arn:aws:s3:::smss-backups" or r.startswith("arn:aws:s3:::smss-backups/") for r in res): errs.append("outside smss-backups")
own = lambda r: ("/archive/%s/" % stanza in r or "/backup/%s/" % stanza in r or r.endswith("/restore-test/%s/*" % stanza)
                 or r.endswith("/mfi-restore/%s/*" % stanza))
if not all(own(r) for r in objs): errs.append("object resources outside own stanza: %s" % sorted(r for r in objs if not own(r)))
deletes = any("s3:DeleteObject" in s["Action"] for s in allow)
if deletes != may_delete or (not may_delete and "s3:DeleteObject" not in deny): errs.append("DeleteObject allowed=%s" % deletes)
if "s3:DeleteObjectVersion" not in deny: errs.append("DeleteObjectVersion not denied")
for s in allow:
    if "s3:PutObject" in s["Action"] and not may_delete and any("/backup/" in r for r in s["Resource"]): errs.append("archive key writes backups")
print("; ".join(errs) or "OK")' "$2" "$3"
}
for spec in pgbackrest-smss:smss:True pgbackrest-smss-reporting:smss-reporting:True \
            pgbackrest-smss-archive:smss:False pgbackrest-smss-reporting-archive:smss-reporting:False; do
  IFS=: read -r u st del <<<"$spec"
  v=$(policy_check "$u" "$st" "$del" 2>&1)
  [ "$v" = OK ] && ok "security: $u limited to stanza $st in smss-backups, delete=$del" || bad "security: $u limited to stanza $st in smss-backups, delete=$del" "$v"
done
if grep -nE '(user add|--user|S3_KEY_SECRET=).*\$\(cat' "$HERE/objectstore/users.sh" "$B"/*.sh >/dev/null; then
  bad "security: no backup secret on a command line" "$(grep -nE '(user add|--user).*\$\(cat' "$HERE/objectstore/users.sh" "$B"/*.sh)"
else ok "security: no backup secret on a command line"; fi
v=$(SMSS_BACKUP_NONCURRENT_DAYS= sh -c 'grep -o "SMSS_BACKUP_NONCURRENT_DAYS:-[0-9]*" "$1" | head -1 | cut -d- -f2' _ "$HERE/objectstore/bootstrap.sh")
[ "${v:-0}" -ge 35 ] && [ "$(q "$M" "m['objectstore-bootstrap']['environment']['SMSS_BACKUP_NONCURRENT_DAYS']")" = "$v" ] \
  && ok "NFR_AVL_006 expired backups stay recoverable >= 35 days (configurable)" || bad "NFR_AVL_006 expired backups stay recoverable >= 35 days (configurable)" "$v"
grep -q 'smss-backups' "$HERE/objectstore/service-buckets.list" && bad "security: no service may read the backups" || ok "security: no service may read the backups"

CRON=$(env $(env | grep -oE '^SMSS_(BACKUP|RESTORE|RTO)[A-Z_]*' | sed 's/^/-u /') sh "$B/sidecar.sh" --print-crontab)
for job in "backup.sh daily" "backup.sh monthly" "backup.sh yearly" "restore-test.sh"; do
  [[ "$CRON" == *"$job"* ]] && ok "NFR_AVL_006 sidecar schedules $job" || bad "NFR_AVL_006 sidecar schedules $job" "$CRON"
done

echo "== static: single-MFI restore plans (tenancy levels 1-3)"
R="$B/restore-mfi.sh"
out=$(sh "$R" --plan --level 1 --mfi 3f2b8c1e-9a4d-4e7b-8c21-5d6e7f809a1b --target-time "2026-12-01 10:00:00+03" 2>&1)
[[ "$out" == *"level 1 logical restore by mfi_id 3f2b8c1e"* && "$out" == *"2026-12-01 10:00:00+03"* ]] \
  && ok "NFR_AVL_006 level 1: logical restore by mfi_id to a point in time" || bad "NFR_AVL_006 level 1: logical restore by mfi_id to a point in time" "$out"
out=$(sh "$R" --plan --level 2 --schema finance_mfi_b,aml_mfi_b 2>&1)
[[ "$out" == *"level 2 schema restore of finance_mfi_b,aml_mfi_b"* ]] && ok "NFR_AVL_006 level 2: schema restore" || bad "NFR_AVL_006 level 2: schema restore" "$out"
out=$(sh "$R" --plan --level 3 --db smss_mfi_acme 2>&1)
[[ "$out" == *"level 3 database restore of smss_mfi_acme"* ]] && ok "NFR_AVL_006 level 3: database restore" || bad "NFR_AVL_006 level 3: database restore" "$out"
for bad_args in "--level 1 --mfi x' --plan" "--level 2 --schema a;drop --plan" "--level 3 --plan" "--level 4 --plan" \
                "--level 3 --db smss_mfi_a --target-time now()' --plan" "--level 3 --db smss --bogus --plan" "--plan --level"; do
  # shellcheck disable=SC2086
  if sh "$R" $bad_args >/dev/null 2>&1; then bad "NFR_AVL_006 restore-mfi refuses: $bad_args"; else ok "NFR_AVL_006 restore-mfi refuses: $bad_args"; fi
done

echo "== static: runbook and evidence pack"
RB="$B/RUNBOOK.md"; EP="$B/evidence-pack-template.md"
has() { grep -qiF -- "$2" "$1"; }
for s in "full-stack recovery" "RTO" "4 hours" "elapsed" "restore-test.sh" "restore-mfi.sh" "--target-time" "pgbackrest.sh restore" \
         "pgbackrest-reporting sh /opt/smss-backup/restore-mfi.sh" "--db smss_reporting"; do
  has "$RB" "$s" && ok "NFR_AVL_004 runbook covers '$s'" || bad "NFR_AVL_004 runbook covers '$s'"
done
for s in "Bank of Tanzania" "board" "D-14" "RTO" "RPO" "evidence record" "sign-off"; do
  has "$EP" "$s" && ok "NFR_AVL_005 evidence-pack template covers '$s'" || bad "NFR_AVL_005 evidence-pack template covers '$s'"
done
for f in "$RB" "$EP"; do
  has "$f" "NFR-AVL-007" && has "$f" "synchronous" && has "$f" "production target" \
    && ok "NFR_AVL_007 $(basename "$f") records synchronous commit to a standby as a production target (D-14)" \
    || bad "NFR_AVL_007 $(basename "$f") records synchronous commit to a standby as a production target (D-14)"
done

if [ "$LIVE" != 1 ]; then echo "backup-test (static): $PASS passed, $FAIL failed"; [ "$FAIL" -eq 0 ]; exit; fi

echo "== live: isolated project $PROJECT"
"${DC[@]}" build postgres >/dev/null 2>&1 || { bad "build smss/postgres:dev"; exit 1; }
"${DC[@]}" up -d pgbackrest pgbackrest-reporting >"$WORK/up.log" 2>&1
healthy() { [ "$(docker inspect -f '{{.State.Health.Status}}' "$("${DC[@]}" ps -q "$1")" 2>/dev/null)" = healthy ]; }
for i in $(seq 1 200); do healthy pgbackrest && healthy pgbackrest-reporting && break; sleep 3; done
if ! { healthy pgbackrest && healthy pgbackrest-reporting; }; then
  bad "both backup sidecars become healthy" "" "$(cat "$WORK/up.log"; "${DC[@]}" logs --tail 30 pgbackrest pgbackrest-reporting 2>&1)"
  echo "backup-test: $PASS passed, $FAIL failed"; exit 1
fi
ok "NFR_AVL_006 both backup sidecars healthy (stanzas created, archiving checked)"
psql_live() { "${DC[@]}" exec -T postgres psql -X -q -t -A -v ON_ERROR_STOP=1 -U postgres "$@"; }
sidecar() { "${DC[@]}" exec -T -u postgres "$@"; }
for s in pgbackrest pgbackrest-reporting; do
  sidecar "$s" sh /opt/smss-backup/pgbackrest.sh info --repo=1 2>&1 | grep -q 'full backup' \
    && ok "NFR_AVL_006 $s took the first daily full backup on start" || bad "NFR_AVL_006 $s took the first daily full backup on start"
done
for t in monthly yearly; do
  expect "NFR_AVL_006 $t tier backup" sidecar pgbackrest sh /opt/smss-backup/backup.sh "$t"
done
info=$(sidecar pgbackrest sh /opt/smss-backup/pgbackrest.sh info 2>&1)
for r in repo1 repo2 repo3; do
  grep -q "$r: backup set size" <<<"$info" && ok "NFR_AVL_006 $r holds a full backup" || bad "NFR_AVL_006 $r holds a full backup" "" "$info"
done

M1=11111111-1111-4111-8111-111111111111; M2=22222222-2222-4222-8222-222222222222
"${DC[@]}" exec -T postgres sh /opt/smss/create-mfi-database.sh smss_mfi_c >/dev/null
psql_live -d smss >/dev/null <<SQL
CREATE TABLE finance.backup_probe (id serial PRIMARY KEY, mfi_id uuid NOT NULL, amount numeric(18,2) NOT NULL);
ALTER TABLE finance.backup_probe ENABLE ROW LEVEL SECURITY; ALTER TABLE finance.backup_probe FORCE ROW LEVEL SECURITY;
INSERT INTO finance.backup_probe (mfi_id, amount) SELECT CASE WHEN g % 3 = 0 THEN '$M1'::uuid ELSE '$M2'::uuid END, g FROM generate_series(1, 30) g;
CREATE SCHEMA finance_mfi_b; CREATE TABLE finance_mfi_b.backup_probe (mfi_id uuid NOT NULL, amount numeric(18,2));
INSERT INTO finance_mfi_b.backup_probe SELECT '33333333-3333-4333-8333-333333333333', g FROM generate_series(1, 5) g;
SQL
psql_live -d smss_mfi_c -c "CREATE TABLE finance.backup_probe (mfi_id uuid NOT NULL, x int); INSERT INTO finance.backup_probe SELECT '44444444-4444-4444-8444-444444444444', g FROM generate_series(1, 7) g" >/dev/null

for s in pgbackrest pgbackrest-reporting; do
  out=$(sidecar "$s" sh /opt/smss-backup/restore-test.sh 2>&1)
  [[ "$out" == *"RESULT PASS"* ]] && ok "NFR_AVL_006 monthly restore test of $s: scratch instance, row counts match, PASS" \
    || bad "NFR_AVL_006 monthly restore test of $s: scratch instance, row counts match, PASS" "" "$(grep -v INFO <<<"$out")"
done
ev=$(sidecar pgbackrest sh -c 'cat $(ls -t /var/lib/smss-backup/evidence/restore-test-smss-2*.json | head -1)')
v=$(python3 -c 'import json,sys; d=json.loads(sys.argv[1]); t={x["table"]: x for x in d["tables"] if x["database"]=="smss"}; print(d["result"], d["within_rto"], t["finance.backup_probe"]["restored_rows"])' "$ev" 2>&1)
[ "$v" = "PASS True 30" ] && ok "NFR_AVL_006 evidence record: PASS, within RTO, probe table restored with 30 rows" \
  || bad "NFR_AVL_006 evidence record: PASS, within RTO, probe table restored with 30 rows" "$v"
v=$(python3 -c 'import json,sys; d=json.loads(sys.argv[1]); print(sorted((x["repo"], x["status"] in ("VERIFIED", "RESTORED")) for x in d["tiers"]))' "$ev" 2>&1)
[ "$v" = "[(2, True), (3, True)]" ] && ok "NFR_AVL_006 restore test verifies the monthly and yearly tiers (repo 2 / 3)" \
  || bad "NFR_AVL_006 restore test verifies the monthly and yearly tiers (repo 2 / 3)" "$v"
objs=$(docker run --rm --network "${PROJECT}_smss-internal" -e AWS_ACCESS_KEY_ID=smssadmin -e AWS_SECRET_ACCESS_KEY=smssadmin-secret \
  -e AWS_DEFAULT_REGION=us-east-1 amazon/aws-cli:2.43.3 --endpoint-url http://objectstore:9000 s3 ls s3://smss-backups/evidence/restore-test/ --recursive 2>&1)
grep -q 'restore-test/smss/' <<<"$objs" && grep -q 'restore-test/smss-reporting/' <<<"$objs" \
  && ok "NFR_AVL_006 evidence records stored in s3://smss-backups/evidence" || bad "NFR_AVL_006 evidence records stored in s3://smss-backups/evidence" "" "$objs"

# PITR: rows of MFI 1 deleted after time T come back in a level-1 restore to T
T=$(psql_live -d smss -c "SELECT to_char(clock_timestamp() AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS+00')")
sleep 2
psql_live -d smss -c "DELETE FROM finance.backup_probe WHERE mfi_id = '$M1'" >/dev/null
sidecar pgbackrest sh /opt/smss-backup/pgbackrest.sh check --log-level-console=warn >/dev/null 2>&1   # archive the delete
out=$(sidecar pgbackrest sh /opt/smss-backup/restore-mfi.sh --level 1 --mfi "$M1" --target-time "$T" 2>&1)
man=$(sidecar pgbackrest sh -c 'cat $(ls -td /var/lib/smss-backup/mfi-restore/*-L1 | head -1)/manifest' 2>&1)
grep -qE '^finance\.backup_probe\|10\|[0-9]{3}\.csv$' <<<"$man" && ok "NFR_AVL_006 level 1 point-in-time restore by mfi_id brings back the 10 deleted rows" \
  || bad "NFR_AVL_006 level 1 point-in-time restore by mfi_id brings back the 10 deleted rows" "" "$out
$man"
out=$(sidecar pgbackrest sh /opt/smss-backup/restore-mfi.sh --level 2 --schema finance_mfi_b 2>&1)
v=$(sidecar pgbackrest sh -c 'pg_restore -l $(ls -td /var/lib/smss-backup/mfi-restore/*-L2 | head -1)/schemas.dump' 2>&1)
grep -q 'TABLE DATA finance_mfi_b backup_probe' <<<"$v" && ok "NFR_AVL_006 level 2 schema restore extract" || bad "NFR_AVL_006 level 2 schema restore extract" "" "$out"
out=$(sidecar pgbackrest sh /opt/smss-backup/restore-mfi.sh --level 3 --db smss_mfi_c 2>&1)
v=$(sidecar pgbackrest sh -c 'pg_restore -l $(ls -td /var/lib/smss-backup/mfi-restore/*-L3 | head -1)/smss_mfi_c.dump' 2>&1)
grep -q 'TABLE DATA finance backup_probe' <<<"$v" && ok "NFR_AVL_006 level 3 database restore extract" || bad "NFR_AVL_006 level 3 database restore extract" "" "$out"
restarts=$("${DC[@]}" logs postgres 2>&1 | grep -c 'terminating any other active server processes')
[ "$restarts" = 0 ] && ok "NFR_AVL_006 WAL archiving never restarted PostgreSQL" || bad "NFR_AVL_006 WAL archiving never restarted PostgreSQL" "$restarts restarts"

echo "backup-test: $PASS passed, $FAIL failed"
[ "$FAIL" -eq 0 ]
