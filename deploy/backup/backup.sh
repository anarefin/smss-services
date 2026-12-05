#!/bin/sh
# Full backup of one tier (platform-compose#06, NFR-AVL-006), run by the sidecar's crond as postgres:
#   backup.sh daily     repo 1: daily full; with continuous WAL it gives the PITR window (35 days)
#   backup.sh monthly   repo 2: monthly full, 12 kept
#   backup.sh yearly    repo 3: yearly full, 10 kept
# pgBackRest expires old backups and WAL of that repository after each backup (retention from
# PGBACKREST_REPO<n>_RETENTION_*). Backups and restore tests of one cluster run one at a time (flock).
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
. "$HERE/lib.sh"
TIER="${1:?usage: backup.sh daily|monthly|yearly}"
REPO=$(tier_repo "$TIER")
STATE=/var/lib/smss-backup
mkdir -p "$STATE/evidence"
exec 9>"$STATE/backup.lock"
flock 9
echo "backup: $TIER full of stanza $PGBACKREST_STANZA to repo $REPO started $(date -u +%FT%TZ)"
started=$(date +%s)
sh "$HERE/pgbackrest.sh" backup --repo="$REPO" --type=full --annotation="smss-tier=$TIER"
elapsed=$(( $(date +%s) - started ))
echo "backup: $TIER done in $elapsed s"
printf '%s|%s|%s|%s\n' "$(date -u +%FT%TZ)" "$PGBACKREST_STANZA" "$TIER" "$elapsed" >> "$STATE/evidence/backups.log"
