#!/bin/sh
# pgBackRest with the object-store secret read from a file (platform-compose#06). Every pgBackRest call in
# the stack goes through here: archive_command of both clusters, the sidecars, and the restore_command that
# `pgbackrest restore` writes (PGBACKREST_CMD). The secret never sits in a container environment or in
# docker-compose.yml; only the access key name (pgbackrest) does.
set -eu
f="${SMSS_BACKUP_S3_SECRET_FILE:-/run/smss-backup-creds/pgbackrest}"
[ -r "$f" ] || { echo "pgbackrest.sh: object-store secret $f not readable" >&2; exit 1; }
s=$(cat "$f")
export PGBACKREST_REPO1_S3_KEY_SECRET="$s" PGBACKREST_REPO2_S3_KEY_SECRET="$s" PGBACKREST_REPO3_S3_KEY_SECRET="$s"
exec pgbackrest "$@"
