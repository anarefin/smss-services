#!/bin/sh
# Monthly automated restore test (platform-compose#06, NFR-AVL-006), run by the sidecar's crond as postgres,
# or by hand:  docker compose -f deploy/docker-compose.yml exec -u postgres pgbackrest sh /opt/smss-backup/restore-test.sh
#  1. counts the rows of every permanent table of every database (one snapshot per database), creates a
#     named restore point, counts again, and forces the WAL holding the restore point into the archive;
#  2. restores the latest daily backup plus WAL up to that restore point into a scratch instance (PITR);
#  3. counts the rows in the scratch instance and compares (lib.sh compare_counts);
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
F="$STATE/evidence/restore-test-$PGBACKREST_STANZA-$TS.json"
evidence_json restore-test "$PGBACKREST_STANZA" "$RP" "$STARTED" "$FINISHED" "$elapsed" \
  "$(param SMSS_RTO_TARGET_SECONDS)" "${SET:-unknown}" "$W/compare" > "$F"
grep -v '|MATCH|' "$W/compare" | sed 's/^/restore-test: /'
s3_put "$F" "evidence/restore-test/$PGBACKREST_STANZA/$TS.json" \
  || echo "restore-test: WARNING evidence upload failed; the record stays in $F" >&2
echo "restore-test: evidence $F"
grep -q '^RESULT PASS$' "$W/compare"
