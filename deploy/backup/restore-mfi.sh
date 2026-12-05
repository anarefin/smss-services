#!/bin/sh
# Single-MFI restore for each tenancy level (platform-compose#06, NFR-AVL-006, SHARED-CORE §5.2), run as
# postgres in the operational backup sidecar:
#   docker compose -f deploy/docker-compose.yml exec -u postgres pgbackrest sh /opt/smss-backup/restore-mfi.sh \
#     --level 1 --mfi <mfi_id uuid>            [--db smss]  [--target-time '2026-12-01 10:00:00+03']
#     --level 2 --schema <schema>[,<schema>…]  [--db smss]  [--target-time …]
#     --level 3 --db smss_mfi_<code>                         [--target-time …]
#   add --plan to print the steps without running them.
# The whole cluster is restored to the target (PITR; latest when no --target-time) into a scratch instance;
# only the MFI's data is extracted from it, never written to the live cluster by this script:
#   level 1  logical restore by mfi_id: every table with an mfi_id column -> NNN.csv (001, 002, ...) of that
#            MFI's rows + load.sql (\copy) + manifest ("<schema>.<table>|<rows>|<NNN.csv>"). Every statement is
#            built by PostgreSQL format() (%I identifiers, %L the mfi_id); a schema or table whose name is not a
#            plain lower-case identifier is skipped with a warning (none exist: services use such names only).
#   level 2  schema restore: pg_dump -Fc of the MFI's schema(s)        -> schemas.dump
#   level 3  database restore: pg_dump -Fc of the MFI's own database   -> <db>.dump
# Output: /var/lib/smss-backup/mfi-restore/<timestamp>-L<level>/ and the same files as a tar.gz in
# s3://smss-backups/mfi-restore/<stanza>/. Loading into the live cluster is the runbook step (RUNBOOK.md §4), after
# the owning services' maker-checker approval. The scratch instance runs as superuser, so RLS does not hide rows.
set -eu
set -o pipefail      # a failed step in a pipeline fails the run (busybox ash and bash both support it)
HERE=$(cd "$(dirname "$0")" && pwd)
. "$HERE/lib.sh"
die() { echo "restore-mfi: $*" >&2; exit 2; }
LEVEL=""; MFI=""; SCHEMAS=""; DB=""; TARGET=""; PLAN=0
while [ "$#" -gt 0 ]; do
  case "$1" in
    --level|--mfi|--schema|--db|--target-time) [ "$#" -ge 2 ] || die "$1 needs a value" ;;
  esac
  case "$1" in
    --level) LEVEL="$2"; shift 2 ;;
    --mfi) MFI="$2"; shift 2 ;;
    --schema) SCHEMAS="$2"; shift 2 ;;
    --db) DB="$2"; shift 2 ;;
    --target-time) TARGET="$2"; shift 2 ;;
    --plan) PLAN=1; shift ;;
    *) die "unknown option $1" ;;
  esac
done
case "$LEVEL" in
  1) is_uuid "$MFI" || die "level 1 needs --mfi <uuid>"; DB="${DB:-smss}" ;;
  2) [ -n "$SCHEMAS" ] || die "level 2 needs --schema <schema>[,<schema>]"
     for s in $(echo "$SCHEMAS" | tr ',' ' '); do is_ident "$s" || die "invalid schema name '$s'"; done
     DB="${DB:-smss}" ;;
  3) [ -n "$DB" ] || die "level 3 needs --db <database>" ;;
  *) die "--level must be 1, 2 or 3" ;;
esac
is_ident "$DB" || die "invalid database name '$DB'"
case "$TARGET" in
  "") TARGET_OPTS="--type=default"; TARGET_DESC="latest archived WAL" ;;
  *[!0-9:\ +.-]*) die "--target-time must look like 'YYYY-MM-DD HH:MM:SS+03'" ;;
  *) TARGET_OPTS="--type=time"; TARGET_DESC="$TARGET" ;;
esac

TS=$(date -u +%Y%m%dT%H%M%SZ)
OUT_REL="mfi-restore/$TS-L$LEVEL"
echo "plan: restore stanza ${PGBACKREST_STANZA:-smss} (repo 1) to $TARGET_DESC into a scratch instance"
case "$LEVEL" in
  1) echo "plan: level 1 logical restore by mfi_id $MFI from database $DB: every table with an mfi_id column -> NNN.csv + load.sql + manifest" ;;
  2) echo "plan: level 2 schema restore of $SCHEMAS from database $DB -> pg_dump -Fc schemas.dump" ;;
  3) echo "plan: level 3 database restore of $DB -> pg_dump -Fc $DB.dump" ;;
esac
echo "plan: write /var/lib/smss-backup/$OUT_REL and s3://\${bucket}/mfi-restore/${PGBACKREST_STANZA:-smss}/$TS-L$LEVEL.tar.gz; the live cluster is not changed"
[ "$PLAN" = 1 ] && exit 0

. "$HERE/scratch.sh"
OUT="$STATE/$OUT_REL"
mkdir -p "$OUT" "$STATE/scratch"
exec 8>"$STATE/scratch.lock"
flock 8
trap scratch_stop EXIT
if [ -n "$TARGET" ]; then SET=$(scratch_restore "$TARGET_OPTS" --target="$TARGET" --target-action=promote)
else SET=$(scratch_restore "$TARGET_OPTS"); fi
scratch_start
[ "$(scratch_psql -d postgres -c "SELECT 1 FROM pg_database WHERE datname = '$DB'")" = 1 ] \
  || die "database $DB is not in the restored cluster"
case "$LEVEL" in
  1)
    : > "$OUT/manifest"; : > "$OUT/load.sql"
    # Tables with an mfi_id column; the name check is done here in SQL and again in the shell (is_ident).
    TABLES_SQL="FROM information_schema.columns c JOIN information_schema.tables t USING (table_schema, table_name)
       WHERE c.column_name = 'mfi_id' AND t.table_type = 'BASE TABLE'
         AND c.table_schema NOT IN ('pg_catalog', 'information_schema')"
    IDENT="'^[a-z_][a-z0-9_]{0,62}\$'"
    scratch_psql -d "$DB" -c "SELECT format('%L.%L', table_schema, table_name) $TABLES_SQL
         AND NOT (table_schema ~ $IDENT AND table_name ~ $IDENT) ORDER BY 1" > "$OUT/skipped" \
      || die "listing tables of $DB failed"
    while IFS= read -r x; do echo "restore-mfi: WARNING skipped table $x: name is not a plain identifier" >&2; done < "$OUT/skipped"
    scratch_psql -d "$DB" -c "SELECT table_schema || ' ' || table_name $TABLES_SQL
         AND table_schema ~ $IDENT AND table_name ~ $IDENT ORDER BY 1" > "$OUT/tables" \
      || die "listing tables of $DB failed"
    [ -s "$OUT/tables" ] || die "no table with an mfi_id column in $DB"
    n=0
    while IFS=' ' read -r s t; do
      if ! is_ident "$s" || ! is_ident "$t"; then echo "restore-mfi: WARNING skipped table '$s' '$t'" >&2; continue; fi
      n=$((n+1)); f=$(printf '%03d.csv' "$n")
      copy=$(scratch_psql -d "$DB" -v s="$s" -v t="$t" -v m="$MFI" <<'SQL'
SELECT format('COPY (SELECT * FROM %I.%I WHERE mfi_id = %L) TO STDOUT WITH (FORMAT csv, HEADER)', :'s', :'t', :'m');
SQL
      ) || die "building the extract of $s.$t failed"
      scratch_psql -d "$DB" -c "$copy" > "$OUT/$f" < /dev/null || die "extracting $s.$t failed"
      scratch_psql -d "$DB" -v s="$s" -v t="$t" -v f="$f" >> "$OUT/load.sql" <<'SQL' || die "building load.sql failed"
SELECT format('\copy %I.%I FROM %L WITH (FORMAT csv, HEADER)', :'s', :'t', :'f');
SQL
      echo "$s.$t|$(( $(wc -l < "$OUT/$f") - 1 ))|$f" >> "$OUT/manifest"
    done < "$OUT/tables"
    rm -f "$OUT/tables" "$OUT/skipped" ;;
  2)
    set --; for s in $(echo "$SCHEMAS" | tr ',' ' '); do
      [ "$(scratch_psql -d "$DB" -c "SELECT 1 FROM pg_namespace WHERE nspname = '$s'")" = 1 ] || die "schema $s not in $DB"
      set -- "$@" -n "$s"; done
    pg_dump -h "$SCRATCH_SOCK" -p "$SCRATCH_PORT" -U postgres -d "$DB" -Fc "$@" -f "$OUT/schemas.dump" ;;
  3)
    pg_dump -h "$SCRATCH_SOCK" -p "$SCRATCH_PORT" -U postgres -d "$DB" -Fc -f "$OUT/$DB.dump" ;;
esac
scratch_stop
printf 'level=%s\nmfi_id=%s\ndatabase=%s\nschemas=%s\ntarget=%s\nbackup_set=%s\nrestored_at=%s\nprovider_mode=SIMULATED\n' \
  "$LEVEL" "$MFI" "$DB" "$SCHEMAS" "$TARGET_DESC" "${SET:-unknown}" "$TS" > "$OUT/restore.info"
tar -czf "$OUT.tar.gz" -C "$STATE/mfi-restore" "$TS-L$LEVEL"
s3_put "$OUT.tar.gz" "mfi-restore/$PGBACKREST_STANZA/$TS-L$LEVEL.tar.gz" || echo "restore-mfi: WARNING upload failed; output stays in $OUT" >&2
echo "restore-mfi: level $LEVEL extract in $OUT"
