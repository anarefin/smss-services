#!/bin/sh
# Monthly automated restore test (platform-compose#06, NFR-AVL-006), run by the sidecar's crond as postgres,
# or by hand:  docker compose -f deploy/docker-compose.yml exec -u postgres pgbackrest sh /opt/smss-backup/restore-test.sh
#  1. counts the rows of every permanent table of every database (one snapshot per database), creates a
#     named restore point, counts again, and forces the WAL holding the restore point into the archive;
#  2. restores the latest daily backup plus WAL up to that restore point into a scratch instance (PITR);
#  3. counts the rows in the scratch instance and compares (lib.sh compare_counts);
#  3b. checks the monthly and yearly tiers (repo 2 / 3): `pgbackrest verify` of the newest set of each, and on
#     alternate months (SMSS_RESTORE_TEST_TIER_RESTORE) a scratch restore of the newest monthly set;
#  4. writes the evidence record (JSON) to /var/lib/smss-backup/evidence and to
#     s3://smss-backups/evidence/restore-test/<stanza>/<timestamp>.json; removes the scratch instance.
# The elapsed time is the measured restore time of this cluster, checked against the RTO (NFR-AVL-004).
# Exit code 0 = PASS.
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
. "$HERE/lib.sh"
. "$HERE/scratch.sh"
validate_params
mkdir -p "$STATE/evidence" "$STATE/scratch"
exec 8>"$STATE/scratch.lock"
flock 8
TS=$(date -u +%Y%m%dT%H%M%SZ)
RP="smss-restore-test-$TS"
W=$(mktemp -d); trap 'scratch_stop; rm -rf "$W"' EXIT
STARTED=$(date -u +%FT%TZ); t0=$(date +%s)
echo "restore-test: stanza $PGBACKREST_STANZA, restore point $RP"

count_rows live_psql > "$W/source"
live_psql -d postgres -c "SELECT pg_create_restore_point('$RP')" >/dev/null
count_rows live_psql > "$W/after"
sh "$HERE/pgbackrest.sh" check --log-level-console=warn   # switches WAL and waits until the restore point is archived

SET=$(scratch_restore --type=name --target="$RP" --target-action=promote)
scratch_start
count_rows scratch_psql > "$W/restored"
scratch_stop

compare_counts "$W/source" "$W/after" "$W/restored" > "$W/compare"
FINISHED=$(date -u +%FT%TZ); elapsed=$(( $(date +%s) - t0 ))

# Monthly / yearly tiers (repo 2 / 3), kept cheap: `pgbackrest verify` of each tier's newest backup set (files,
# manifest and the WAL that makes it consistent are intact and readable); and, on the months
# SMSS_RESTORE_TEST_TIER_RESTORE says (alternate = even months), a scratch restore of the newest monthly set to
# its consistent point. A tier with no backup yet (yearly in the first year) is EMPTY, which is not a failure.
: > "$W/tiers"
for tier in monthly yearly; do
  repo=$(tier_repo "$tier")
  if ! sh "$HERE/pgbackrest.sh" info --repo="$repo" --output=json > "$W/info" 2>&1; then
    echo "$repo|$tier|FAIL|-" >> "$W/tiers"; sed "s/^/restore-test: info repo $repo: /" "$W/info" >&2; continue
  fi
  label=$(latest_label < "$W/info")
  if [ -z "$label" ]; then echo "$repo|$tier|EMPTY|-" >> "$W/tiers"; echo "restore-test: repo $repo ($tier) has no backup yet"; continue; fi
  st=VERIFIED
  if ! sh "$HERE/pgbackrest.sh" verify --repo="$repo" --set="$label" --log-level-console=warn > "$W/verify" 2>&1; then
    st=FAIL; sed "s/^/restore-test: verify repo $repo: /" "$W/verify" >&2
  elif [ "$tier" = monthly ] && tier_restore_due "$(date +%m)" "$(param SMSS_RESTORE_TEST_TIER_RESTORE)"; then
    if SCRATCH_REPO="$repo" scratch_restore --set="$label" --type=immediate --target-action=promote >/dev/null \
       && scratch_start && [ -n "$(databases scratch_psql)" ]; then st=RESTORED; else st=FAIL; fi
    scratch_stop
  fi
  echo "$repo|$tier|$st|$label" >> "$W/tiers"
  echo "restore-test: repo $repo ($tier) newest set $label: $st"
done

F="$STATE/evidence/restore-test-$PGBACKREST_STANZA-$TS.json"
evidence_json restore-test "$PGBACKREST_STANZA" "$RP" "$STARTED" "$FINISHED" "$elapsed" \
  "$(param SMSS_RTO_TARGET_SECONDS)" "${SET:-unknown}" "$W/compare" "$W/tiers" > "$F"
grep -v '|MATCH|' "$W/compare" | grep -v '^RESULT ' | sed 's/^/restore-test: /'
RESULT=$(sed -n 's/.*"result":"\([A-Z]*\)".*/\1/p' "$F")
echo "restore-test: RESULT $RESULT (row counts: $(sed -n 's/^RESULT //p' "$W/compare"); tiers: $(cut -d'|' -f2,3 "$W/tiers" | tr '\n' ' '))"
s3_put "$F" "evidence/restore-test/$PGBACKREST_STANZA/$TS.json" \
  || echo "restore-test: WARNING evidence upload failed; the record stays in $F" >&2
echo "restore-test: evidence $F"
[ "$RESULT" = PASS ]
