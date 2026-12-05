#!/bin/sh
# pgBackRest with the object-store secret read from a file (platform-compose#06). Every pgBackRest call in
# the stack goes through here: archive_command of both clusters, the sidecars, and the restore_command that
# `pgbackrest restore` writes (PGBACKREST_CMD). The secret never sits in a container environment, in
# docker-compose.yml or on a command line; only the access key name (SMSS_BACKUP_S3_KEY: the container's own
# backup principal, objectstore/users.sh) does.
#
# archive-push queue guard: past PGBACKREST_ARCHIVE_PUSH_QUEUE_MAX pgBackRest DROPS WAL (acknowledges it to
# PostgreSQL without archiving it), which opens a PITR gap. When that happens this wrapper logs an
# "SMSS ALERT" line and appends a timestamp to smss_wal_dropped in the data directory (archive_command runs
# there); postgres-exporter reads its modification time (alerting/postgres-exporter/queries.yaml) and
# alert WalArchiveDropped fires (alerting/rules/backup.yml).
set -eu
f="${SMSS_BACKUP_S3_SECRET_FILE:-/run/smss-backup-creds/secret}"
[ -r "$f" ] || { echo "pgbackrest.sh: object-store secret $f not readable" >&2; exit 1; }
k="${SMSS_BACKUP_S3_KEY:?pgbackrest.sh: SMSS_BACKUP_S3_KEY (backup principal) required}"
s=$(cat "$f")
export PGBACKREST_REPO1_S3_KEY="$k" PGBACKREST_REPO2_S3_KEY="$k" PGBACKREST_REPO3_S3_KEY="$k"
export PGBACKREST_REPO1_S3_KEY_SECRET="$s" PGBACKREST_REPO2_S3_KEY_SECRET="$s" PGBACKREST_REPO3_S3_KEY_SECRET="$s"
case " $* " in
  *" archive-push "*) ;;
  *) exec pgbackrest "$@" ;;
esac
rc=0
out=$(pgbackrest "$@" 2>&1) || rc=$?
[ -z "$out" ] || printf '%s\n' "$out" >&2
if printf '%s\n' "$out" | grep -q 'dropped WAL file'; then
  echo "SMSS ALERT pgbackrest.sh: archive queue exceeded ${PGBACKREST_ARCHIVE_PUSH_QUEUE_MAX:-?}; WAL DROPPED, point-in-time recovery has a gap until the next full backup" >&2
  date -u +%FT%TZ >> smss_wal_dropped 2>/dev/null || true
fi
exit "$rc"
