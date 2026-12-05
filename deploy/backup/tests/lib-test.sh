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
  unset SMSS_BACKUP_RPO_SECONDS SMSS_BACKUP_ARCHIVE_TIMEOUT SMSS_BACKUP_PITR_DAYS SMSS_BACKUP_MONTHLY_KEEP \
        SMSS_BACKUP_YEARLY_KEEP SMSS_BACKUP_DAILY_CRON SMSS_BACKUP_MONTHLY_CRON SMSS_BACKUP_YEARLY_CRON \
        SMSS_RESTORE_TEST_CRON SMSS_RTO_TARGET_SECONDS 2>/dev/null || true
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
check  "NFR_AVL_006 monthly backups kept 12 by default"                test "$(param SMSS_BACKUP_MONTHLY_KEEP)" = 12
check  "NFR_AVL_006 yearly backups kept 10 by default"                 test "$(param SMSS_BACKUP_YEARLY_KEEP)" = 10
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

# ── single-MFI restore input checks (tenancy levels 1-3) ──
check  "NFR_AVL_006 level 1 takes an mfi_id UUID"        is_uuid 3f2b8c1e-9a4d-4e7b-8c21-5d6e7f809a1b
refute "NFR_AVL_006 level 1 refuses a non-UUID mfi_id"   is_uuid "1' OR '1'='1"
check  "NFR_AVL_006 level 2/3 take SQL identifiers"      is_ident smss_mfi_acme
refute "NFR_AVL_006 identifiers with quotes are refused" is_ident 'a";drop'
refute "NFR_AVL_006 identifiers starting with a digit are refused" is_ident 1abc

echo "lib-test: $PASS passed, $FAIL failed"
[ "$FAIL" -eq 0 ]
