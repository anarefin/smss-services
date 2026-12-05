#!/bin/sh
# Backup sidecar entrypoint (platform-compose#06), one per PostgreSQL cluster (`pgbackrest` for the
# operational cluster, `pgbackrest-reporting` for the reporting store). Runs as root only to start crond;
# every pgBackRest / psql step runs as postgres (the owner of the data directory it reads read-only).
#   1. checks the backup parameters (lib.sh validate_params);
#   2. creates the pgBackRest stanza in all three repositories (idempotent) and checks WAL archiving;
#   3. takes a first daily full backup when repository 1 has none, so PITR starts at once;
#   4. installs the schedule (daily full, monthly and yearly tiers, monthly restore test) and runs crond.
#   sidecar.sh --print-crontab   prints the rendered schedule and exits (static tests)
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
. "$HERE/lib.sh"
validate_params
if [ "${1:-}" = --print-crontab ]; then render_crontab; exit 0; fi
STATE=/var/lib/smss-backup
as_pg() { gosu postgres "$@"; }
rm -f "$STATE/ready"

i=0
until as_pg pg_isready -q -h "${PGBACKREST_PG1_SOCKET_PATH:-/var/run/postgresql}" -p "${PGBACKREST_PG1_PORT:-5432}"; do
  i=$((i+1)); [ "$i" -gt 120 ] && { echo "sidecar: PostgreSQL not ready"; exit 1; }; sleep 2
done
i=0
until as_pg sh "$HERE/pgbackrest.sh" stanza-create --log-level-console=warn; do   # the object-store user may still be created
  i=$((i+1)); [ "$i" -gt 30 ] && { echo "sidecar: stanza-create failed"; exit 1; }; sleep 5
done
as_pg sh "$HERE/pgbackrest.sh" check --log-level-console=warn
if ! as_pg sh "$HERE/pgbackrest.sh" info --repo=1 --output=json | grep -q '"label"'; then
  echo "sidecar: repository 1 has no backup yet: first daily full"
  as_pg sh "$HERE/backup.sh" daily
fi
render_crontab > /etc/crontabs/root
echo "sidecar: stanza $PGBACKREST_STANZA ready; schedule:"; sed 's/^/  /' /etc/crontabs/root
touch "$STATE/ready"
exec crond -f -l 8 -c /etc/crontabs
