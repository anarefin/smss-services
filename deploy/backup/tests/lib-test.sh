#!/bin/sh
# Unit tests for deploy/backup/lib.sh (platform-compose#06). Pure shell, no containers:
#   sh deploy/backup/tests/lib-test.sh
# Exit code 0 = pass. Expected values come from the ticket and NFR-AVL-003..006, not from the code.
set -u
HERE=$(cd "$(dirname "$0")/.." && pwd)
. "$HERE/lib.sh"
PASS=0; FAIL=0
T=$(mktemp -d "${TMPDIR:-/tmp}/smss-backup-lib.XXXXXX")
trap 'rm -rf "$T"' EXIT
ok()  { echo "PASS $1"; PASS=$((PASS+1)); }
bad() { echo "FAIL $1${2:+ — $2}"; FAIL=$((FAIL+1)); }
check() { name="$1"; shift; if "$@" >/dev/null 2>&1; then ok "$name"; else bad "$name"; fi; }
refute() { name="$1"; shift; if "$@" >/dev/null 2>&1; then bad "$name" "expected failure"; else ok "$name"; fi; }
contains() { printf '%s\n' "$1" | grep -qF -- "$2"; }

defaults() {
  unset SMSS_BACKUP_RPO_SECONDS SMSS_BACKUP_ARCHIVE_TIMEOUT SMSS_BACKUP_PITR_DAYS SMSS_BACKUP_MONTHLY_RETENTION_DAYS \
        SMSS_BACKUP_YEARLY_RETENTION_DAYS SMSS_BACKUP_DAILY_CRON SMSS_BACKUP_MONTHLY_CRON SMSS_BACKUP_YEARLY_CRON \
        SMSS_RESTORE_TEST_CRON SMSS_RTO_TARGET_SECONDS SMSS_RESTORE_TEST_TIER_RESTORE 2>/dev/null || true
}

# ── NFR-AVL-003: WAL archiving interval keeps data loss within the 5-minute RPO, configurable ──
defaults
check  "NFR_AVL_003 default RPO is 300 s [Default]"                    test "$(param SMSS_BACKUP_RPO_SECONDS)" = 300
check  "NFR_AVL_003 default archive timeout is inside the RPO"         test "$(param SMSS_BACKUP_ARCHIVE_TIMEOUT)" -lt 300
check  "NFR_AVL_003 default parameters validate"                       validate_params
SMSS_BACKUP_ARCHIVE_TIMEOUT=300; export SMSS_BACKUP_ARCHIVE_TIMEOUT
refute "NFR_AVL_003 archive timeout equal to the RPO is refused"       validate_params
SMSS_BACKUP_RPO_SECONDS=900 SMSS_BACKUP_ARCHIVE_TIMEOUT=600; export SMSS_BACKUP_RPO_SECONDS
check  "NFR_AVL_003 RPO is configurable (OI-23: 900 s with 600 s timeout)" validate_params
SMSS_BACKUP_ARCHIVE_TIMEOUT=abc
refute "NFR_AVL_003 non-numeric archive timeout is refused"            validate_params
defaults

# ── NFR-AVL-006: retention tiers, configurable ──
check  "NFR_AVL_006 point-in-time window defaults to 35 days"          test "$(param SMSS_BACKUP_PITR_DAYS)" = 35
check  "NFR_AVL_006 monthly backups kept 12 months (>= 365 days) by default" test "$(param SMSS_BACKUP_MONTHLY_RETENTION_DAYS)" -ge 365
check  "NFR_AVL_006 yearly backups kept 10 years (>= 3652 days) by default"   test "$(param SMSS_BACKUP_YEARLY_RETENTION_DAYS)" -ge 3652
SMSS_BACKUP_YEARLY_RETENTION_DAYS=ten; export SMSS_BACKUP_YEARLY_RETENTION_DAYS
refute "NFR_AVL_006 non-numeric yearly retention is refused"           validate_params
defaults
SMSS_BACKUP_PITR_DAYS=0; export SMSS_BACKUP_PITR_DAYS
refute "NFR_AVL_006 zero-day PITR window is refused"                   validate_params
defaults
check  "NFR_AVL_006 tier daily goes to repo 1 (35-day PITR repo)"      test "$(tier_repo daily)" = 1
check  "NFR_AVL_006 tier monthly goes to repo 2"                       test "$(tier_repo monthly)" = 2
check  "NFR_AVL_006 tier yearly goes to repo 3"                        test "$(tier_repo yearly)" = 3
refute "NFR_AVL_006 unknown tier is refused"                           tier_repo weekly

# ── NFR-AVL-006: schedule (daily full, monthly + yearly tiers, monthly restore test) ──
defaults
CRON=$(render_crontab)
if contains "$CRON" "0 1 * * * " && contains "$CRON" "backup.sh daily"; then ok "NFR_AVL_006 daily full backup scheduled at 01:00"; else bad "NFR_AVL_006 daily full backup scheduled at 01:00" "$CRON"; fi
if contains "$CRON" "backup.sh monthly" && printf '%s\n' "$CRON" | grep -q '^[0-9]* [0-9]* 1 \* \* .*backup.sh monthly'; then ok "NFR_AVL_006 monthly backup on day 1"; else bad "NFR_AVL_006 monthly backup on day 1" "$CRON"; fi
if printf '%s\n' "$CRON" | grep -q '^[0-9]* [0-9]* 1 1 \* .*backup.sh yearly'; then ok "NFR_AVL_006 yearly backup on 1 January"; else bad "NFR_AVL_006 yearly backup on 1 January" "$CRON"; fi
if printf '%s\n' "$CRON" | grep -q '^[0-9]* [0-9]* [0-9]* \* \* .*restore-test.sh'; then ok "NFR_AVL_006 restore test scheduled monthly"; else bad "NFR_AVL_006 restore test scheduled monthly" "$CRON"; fi
SMSS_RESTORE_TEST_CRON="15 4 3 * *"; export SMSS_RESTORE_TEST_CRON
if contains "$(render_crontab)" "15 4 3 * * "; then ok "NFR_AVL_006 restore-test schedule is configurable"; else bad "NFR_AVL_006 restore-test schedule is configurable"; fi
SMSS_RESTORE_TEST_CRON="bad cron"
refute "NFR_AVL_006 malformed schedule is refused"                     validate_params
defaults

# ── NFR-AVL-006: restore test compares row counts ──
printf 'smss|finance.journal|10\nsmss|aml.alert|4\nsmss|audit.entry|7\n' > "$T/src"
printf 'smss|finance.journal|10\nsmss|aml.alert|4\nsmss|audit.entry|9\n' > "$T/after"     # audit.entry written during the test
printf 'smss|finance.journal|10\nsmss|aml.alert|4\nsmss|audit.entry|8\n' > "$T/restored"
OUT=$(compare_counts "$T/src" "$T/after" "$T/restored")
if contains "$OUT" "smss|finance.journal|MATCH|10|10" && contains "$OUT" "smss|audit.entry|ACTIVE|7|8" && contains "$OUT" "RESULT PASS"; then
  ok "NFR_AVL_006 restore test: equal counts MATCH, tables written during the test are ACTIVE, result PASS"
else bad "NFR_AVL_006 restore test: equal counts MATCH, tables written during the test are ACTIVE, result PASS" "$OUT"; fi
printf 'smss|finance.journal|9\nsmss|aml.alert|4\nsmss|audit.entry|9\n' > "$T/restored"
OUT=$(compare_counts "$T/src" "$T/src" "$T/restored")
if contains "$OUT" "smss|finance.journal|MISMATCH|10|9" && contains "$OUT" "RESULT FAIL"; then
  ok "NFR_AVL_006 restore test: a quiet table with a different count is a MISMATCH and fails"
else bad "NFR_AVL_006 restore test: a quiet table with a different count is a MISMATCH and fails" "$OUT"; fi
printf 'smss|finance.journal|10\nsmss|aml.alert|4\n' > "$T/restored"
OUT=$(compare_counts "$T/src" "$T/src" "$T/restored")
if contains "$OUT" "smss|audit.entry|MISSING|7|-" && contains "$OUT" "RESULT FAIL"; then
  ok "NFR_AVL_006 restore test: a table missing from the restore fails"
else bad "NFR_AVL_006 restore test: a table missing from the restore fails" "$OUT"; fi
# A table written during the test passes only if the restored count lies between the before and after counts
printf 'smss|audit.entry|7\nsmss|aml.alert|9\n' > "$T/src2"
printf 'smss|audit.entry|9\nsmss|aml.alert|7\n' > "$T/after2"                         # one grew, one shrank
for case in "9|7|PASS|ACTIVE" "7|9|PASS|MATCH" "8|8|PASS|ACTIVE" "10|8|FAIL|OUT_OF_RANGE" "6|8|FAIL|OUT_OF_RANGE" \
            "8|6|FAIL|OUT_OF_RANGE" "8|10|FAIL|OUT_OF_RANGE" "0|8|FAIL|OUT_OF_RANGE"; do
  IFS='|' read -r ra rb want st <<EOC
$case
EOC
  printf 'smss|audit.entry|%s\nsmss|aml.alert|%s\n' "$ra" "$rb" > "$T/restored2"
  OUT=$(compare_counts "$T/src2" "$T/after2" "$T/restored2")
  name="NFR_AVL_006 restore test: active tables restored with $ra (7..9) and $rb (9..7) -> $want"
  if contains "$OUT" "RESULT $want" && contains "$OUT" "|$st|"; then ok "$name"; else bad "$name" "$OUT"; fi
done
printf 'smss|t|5\n' > "$T/s3"; printf 'smss|t|0\n' > "$T/a3"; printf 'smss|t|0\n' > "$T/r3"
OUT=$(compare_counts "$T/s3" "$T/a3" "$T/r3")
if contains "$OUT" "smss|t|ACTIVE|5|0" && contains "$OUT" "RESULT PASS"; then ok "NFR_AVL_006 restore test: a table emptied during the test may restore empty"
else bad "NFR_AVL_006 restore test: a table emptied during the test may restore empty" "$OUT"; fi
printf 'smss|t|5\n' > "$T/a3"
OUT=$(compare_counts "$T/s3" "$T/a3" "$T/r3")
if contains "$OUT" "smss|t|MISMATCH|5|0" && contains "$OUT" "RESULT FAIL"; then ok "NFR_AVL_006 restore test: a non-empty table restored empty fails"
else bad "NFR_AVL_006 restore test: a non-empty table restored empty fails" "$OUT"; fi
: > "$T/empty"
OUT=$(compare_counts "$T/empty" "$T/empty" "$T/empty")
if contains "$OUT" "RESULT FAIL"; then ok "NFR_AVL_006 restore test: nothing compared is not evidence (FAIL)"; else bad "NFR_AVL_006 restore test: nothing compared is not evidence (FAIL)" "$OUT"; fi

# ── NFR-AVL-006 / NFR-AVL-004: evidence record ──
printf 'smss|finance.journal|10\nsmss|aml.alert|4\nsmss|audit.entry|7\n' > "$T/restored"
compare_counts "$T/src" "$T/after" "$T/restored" > "$T/cmp"
J=$(evidence_json restore-test smss smss-restore-test-20261205T010000Z 2026-12-05T01:00:00Z 2026-12-05T01:12:30Z 750 14400 "20261205-010000F" "$T/cmp")
for field in '"kind":"restore-test"' '"stanza":"smss"' '"result":"PASS"' '"restore_target":"smss-restore-test-20261205T010000Z"' \
             '"started_at":"2026-12-05T01:00:00Z"' '"finished_at":"2026-12-05T01:12:30Z"' '"elapsed_seconds":750' \
             '"rto_target_seconds":14400' '"within_rto":true' '"backup_set":"20261205-010000F"' '"provider_mode":"SIMULATED"' \
             '{"database":"smss","table":"finance.journal","status":"MATCH","source_rows":10,"restored_rows":10}'; do
  if contains "$J" "$field"; then ok "NFR_AVL_006 evidence record has $field"; else bad "NFR_AVL_006 evidence record has $field" "$J"; fi
done
J=$(evidence_json restore-test smss rp 2026-12-05T01:00:00Z 2026-12-05T06:00:00Z 18000 14400 "x" "$T/cmp")
if contains "$J" '"within_rto":false'; then ok "NFR_AVL_004 elapsed time over the 4-hour RTO is flagged"; else bad "NFR_AVL_004 elapsed time over the 4-hour RTO is flagged" "$J"; fi
check "NFR_AVL_004 RTO target defaults to 4 hours [Default]" test "$(param SMSS_RTO_TARGET_SECONDS)" = 14400
if command -v python3 >/dev/null 2>&1; then
  if printf '%s' "$J" | python3 -c 'import json,sys; json.load(sys.stdin)' 2>/dev/null; then ok "NFR_AVL_006 evidence record is valid JSON"; else bad "NFR_AVL_006 evidence record is valid JSON" "$J"; fi
fi

# ── NFR-AVL-006: restore test also checks the monthly and yearly tiers (repo 2 / 3) ──
J='[{"archive":[],"backup":[{"label":"20261101-013000F","type":"full"},{"label":"20261201-013000F","type":"full"}],"name":"smss"}]'
check  "NFR_AVL_006 latest backup set of a tier is read from pgbackrest info" test "$(printf '%s' "$J" | latest_label)" = 20261201-013000F
check  "NFR_AVL_006 a tier without backups has no latest set"           test -z "$(printf '%s' '[{"backup":[],"name":"smss"}]' | latest_label)"
defaults
check  "NFR_AVL_006 tier restore alternates by default: even month restores" tier_restore_due 12 "$(param SMSS_RESTORE_TEST_TIER_RESTORE)"
refute "NFR_AVL_006 tier restore alternates by default: odd month verifies only" tier_restore_due 01 "$(param SMSS_RESTORE_TEST_TIER_RESTORE)"
check  "NFR_AVL_006 tier restore 'always'"                             tier_restore_due 07 always
refute "NFR_AVL_006 tier restore 'never'"                              tier_restore_due 08 never
SMSS_RESTORE_TEST_TIER_RESTORE=sometimes; export SMSS_RESTORE_TEST_TIER_RESTORE
refute "NFR_AVL_006 unknown tier-restore mode is refused"              validate_params
defaults
printf '2|monthly|RESTORED|20261201-013000F\n3|yearly|EMPTY|-\n' > "$T/tiers"
J=$(evidence_json restore-test smss rp 2026-12-05T01:00:00Z 2026-12-05T01:10:00Z 600 14400 x "$T/cmp" "$T/tiers")
if contains "$J" '"result":"PASS"' && contains "$J" '{"repo":2,"tier":"monthly","status":"RESTORED","backup_set":"20261201-013000F"}' \
   && contains "$J" '{"repo":3,"tier":"yearly","status":"EMPTY","backup_set":null}'; then ok "NFR_AVL_006 evidence record lists the tier checks"
else bad "NFR_AVL_006 evidence record lists the tier checks" "$J"; fi
printf '2|monthly|FAIL|20261201-013000F\n' > "$T/tiers"
J=$(evidence_json restore-test smss rp 2026-12-05T01:00:00Z 2026-12-05T01:10:00Z 600 14400 x "$T/cmp" "$T/tiers")
if contains "$J" '"result":"FAIL"'; then ok "NFR_AVL_006 a failed tier check fails the restore test"; else bad "NFR_AVL_006 a failed tier check fails the restore test" "$J"; fi
if command -v python3 >/dev/null 2>&1; then
  if printf '%s' "$J" | python3 -c 'import json,sys; json.load(sys.stdin)' 2>/dev/null; then ok "NFR_AVL_006 evidence record with tiers is valid JSON"; else bad "NFR_AVL_006 evidence record with tiers is valid JSON" "$J"; fi
fi

# ── NFR-AVL-003: pgbackrest.sh (no real pgBackRest: a stub on PATH) ──
mkdir -p "$T/bin" "$T/pgdata"; printf 's3cret' > "$T/secret"
cat > "$T/bin/pgbackrest" <<'STUB'
#!/bin/sh
echo "key=$PGBACKREST_REPO1_S3_KEY secret=$PGBACKREST_REPO2_S3_KEY_SECRET args=$*"
case "$*" in *archive-push*) [ -n "${STUB_DROP:-}" ] && echo "P00   WARN: dropped WAL file '000000010000000000000003' because archive queue exceeded 4GB" >&2 ;; esac
exit 0
STUB
chmod +x "$T/bin/pgbackrest"
pgb() { (cd "$T/pgdata" && PATH="$T/bin:$PATH" SMSS_BACKUP_S3_SECRET_FILE="$T/secret" SMSS_BACKUP_S3_KEY=pgbackrest-smss-archive sh "$HERE/pgbackrest.sh" "$@" 2>&1); }
OUT=$(pgb info)
if contains "$OUT" "key=pgbackrest-smss-archive secret=s3cret args=info"; then ok "NFR_AVL_003 pgbackrest.sh passes the principal's key and secret by environment"; else bad "NFR_AVL_003 pgbackrest.sh passes the principal's key and secret by environment" "$OUT"; fi
OUT=$(pgb archive-push pg_wal/x)
if [ ! -e "$T/pgdata/smss_wal_dropped" ] && ! contains "$OUT" "SMSS ALERT"; then ok "NFR_AVL_003 a normal archive-push leaves no drop marker"; else bad "NFR_AVL_003 a normal archive-push leaves no drop marker" "$OUT"; fi
OUT=$(STUB_DROP=1; export STUB_DROP; pgb archive-push pg_wal/x)
if [ -s "$T/pgdata/smss_wal_dropped" ] && contains "$OUT" "SMSS ALERT" && contains "$OUT" "dropped WAL file"; then
  ok "NFR_AVL_003 WAL dropped by the archive-push queue limit is logged loudly and marked for the alert"
else bad "NFR_AVL_003 WAL dropped by the archive-push queue limit is logged loudly and marked for the alert" "$OUT"; fi
if (PATH="$T/bin:$PATH" SMSS_BACKUP_S3_SECRET_FILE="$T/secret" sh "$HERE/pgbackrest.sh" info) >/dev/null 2>&1; then
  bad "NFR_AVL_003 pgbackrest.sh refuses to run without a backup principal"; else ok "NFR_AVL_003 pgbackrest.sh refuses to run without a backup principal"; fi

# ── single-MFI restore input checks (tenancy levels 1-3) ──
check  "NFR_AVL_006 level 1 takes an mfi_id UUID"        is_uuid 3f2b8c1e-9a4d-4e7b-8c21-5d6e7f809a1b
refute "NFR_AVL_006 level 1 refuses a non-UUID mfi_id"   is_uuid "1' OR '1'='1"
check  "NFR_AVL_006 level 2/3 take SQL identifiers"      is_ident smss_mfi_acme
refute "NFR_AVL_006 identifiers with quotes are refused" is_ident 'a";drop'
refute "NFR_AVL_006 identifiers starting with a digit are refused" is_ident 1abc

echo "lib-test: $PASS passed, $FAIL failed"
[ "$FAIL" -eq 0 ]
