# shellcheck shell=sh
# Scratch-instance helpers (platform-compose#06), sourced by restore-test.sh and restore-mfi.sh as postgres
# inside a backup sidecar. A scratch instance is a pgBackRest restore of the whole cluster into
# /var/lib/smss-backup/scratch, started on a Unix socket only (no TCP), never archiving, then removed.
STATE=/var/lib/smss-backup
SCRATCH="$STATE/scratch/${PGBACKREST_STANZA:?PGBACKREST_STANZA required}"
SCRATCH_SOCK=/tmp
SCRATCH_PORT="${SMSS_SCRATCH_PORT:-5499}"
LIVE_SOCK="${PGBACKREST_PG1_SOCKET_PATH:-/var/run/postgresql}"
LIVE_PORT="${PGBACKREST_PG1_PORT:-5432}"
HERE="${HERE:-$(cd "$(dirname "$0")" && pwd)}"

live_psql()    { psql -X -q -t -A -v ON_ERROR_STOP=1 -h "$LIVE_SOCK" -p "$LIVE_PORT" -U postgres "$@"; }
scratch_psql() { psql -X -q -t -A -v ON_ERROR_STOP=1 -h "$SCRATCH_SOCK" -p "$SCRATCH_PORT" -U postgres "$@"; }

# Databases holding data: every connectable non-template database except `postgres`
# (smss, smss_mfi_* level-3 databases, keycloak, temporal, smss_reporting).
databases() { "$1" -d postgres -c "SELECT datname FROM pg_database WHERE datallowconn AND NOT datistemplate AND datname <> 'postgres' ORDER BY 1"; }

# count_rows <live_psql|scratch_psql>: "database|schema.table|rows" for every permanent table, one
# REPEATABLE READ snapshot per database. Unlogged and temporary tables are not in a backup, so not counted.
# Each database also gives a "database|<database>|1" line, so a database lost in the restore is MISSING
# and an empty cluster (e.g. a new reporting store) still has something to compare.
count_rows() {
  dbs=$(databases "$1") || return 1
  for db in $dbs; do
    rows=$("$1" -d "$db" <<'SQL'
BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
SELECT format('SELECT %L || ''|'' || count(*) FROM %I.%I', n.nspname || '.' || c.relname, n.nspname, c.relname)
  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE c.relkind IN ('r', 'p') AND c.relpersistence = 'p'
   AND n.nspname NOT IN ('pg_catalog', 'information_schema') AND n.nspname NOT LIKE 'pg_toast%'
 ORDER BY 1 \gexec
COMMIT;
SQL
    ) || { echo "count_rows: counting $db failed" >&2; return 1; }
    echo "$db|<database>|1"
    [ -z "$rows" ] || printf '%s\n' "$rows" | sed "s/^/$db|/"
  done
}

# scratch_restore <pgBackRest restore target options...>: prints the backup set used. Repository 1 (daily)
# unless SCRATCH_REPO names another (the restore test checks the monthly tier, repo 2).
scratch_restore() {
  rm -rf "$SCRATCH"; mkdir -p "$SCRATCH"; chmod 0700 "$SCRATCH"
  out=$(sh "$HERE/pgbackrest.sh" restore --repo="${SCRATCH_REPO:-1}" --pg1-path="$SCRATCH" --archive-mode=off --log-level-console=info "$@" 2>&1) \
    || { printf '%s\n' "$out" >&2; return 1; }
  printf '%s\n' "$out" | sed -n 's/.*restore backup set \([0-9A-Z_-]*\).*/\1/p' | head -1
}

# Starts the restored cluster: replays WAL to the target, promotes, then accepts socket connections only.
scratch_start() {
  pg_ctl -D "$SCRATCH" -w -t "${SMSS_SCRATCH_START_TIMEOUT:-3600}" -l "$SCRATCH.log" -o "\
-c listen_addresses='' -c unix_socket_directories=$SCRATCH_SOCK -p $SCRATCH_PORT \
-c hot_standby=off -c archive_mode=off -c wal_level=replica -c max_wal_senders=0 -c max_replication_slots=0 \
-c shared_buffers=${SMSS_SCRATCH_SHARED_BUFFERS:-32MB} -c max_connections=20 -c work_mem=4MB" start >/dev/null \
    || { tail -40 "$SCRATCH.log" >&2; return 1; }
  # pg_ctl -w can return while WAL replay is still running (hot_standby=off): wait for the promotion
  i=0
  until [ "$(scratch_psql -d postgres -c 'SELECT pg_is_in_recovery()' 2>/dev/null)" = f ]; do
    i=$((i+1))
    if [ "$i" -gt "${SMSS_SCRATCH_START_TIMEOUT:-3600}" ] || [ ! -f "$SCRATCH/postmaster.pid" ]; then
      echo "scratch instance did not finish recovery" >&2; tail -40 "$SCRATCH.log" >&2; return 1
    fi
    sleep 1
  done
}

scratch_stop() {
  [ -f "$SCRATCH/postmaster.pid" ] && pg_ctl -D "$SCRATCH" -m fast -w stop >/dev/null 2>&1
  rm -rf "$SCRATCH" "$SCRATCH.log"
}

# s3_put <local file> <key in the backup bucket>: evidence and extracts next to the backups (SigV4, the
# sidecar's own key). The credentials reach curl as a config on stdin (printf is a shell builtin), never as
# an argument, so they do not show in the process list.
s3_put() {
  s3_secret=$(cat "${SMSS_BACKUP_S3_SECRET_FILE:-/run/smss-backup-creds/secret}") || return 1
  printf 'user = "%s:%s"\n' "${SMSS_BACKUP_S3_KEY:?SMSS_BACKUP_S3_KEY required}" "$s3_secret" |
    curl -fsS -K - --aws-sigv4 "aws:amz:${PGBACKREST_REPO1_S3_REGION:-us-east-1}:s3" \
      -T "$1" "${PGBACKREST_REPO1_S3_ENDPOINT}:${PGBACKREST_REPO1_STORAGE_PORT:-9000}/${PGBACKREST_REPO1_S3_BUCKET}/$2" >/dev/null
  rc=$?; unset s3_secret; return "$rc"
}
