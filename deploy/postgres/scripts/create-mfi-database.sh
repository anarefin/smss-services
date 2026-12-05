#!/bin/sh
# Tenancy level 3 (D-14): an MFI gets its own database in the same PostgreSQL instance, holding the
# same per-service schemas, owned by the same non-superuser service roles as the shared database.
#   docker compose -f deploy/docker-compose.yml exec postgres sh /opt/smss/create-mfi-database.sh <db_name>
# <db_name>: lowercase letters, digits and '_' (e.g. smss_mfi_acme). Idempotent.
set -eu
DB="${1:?usage: create-mfi-database.sh <db_name>}"
case "$DB" in
  *[!a-z0-9_]*|[!a-z]*) echo "invalid database name: $DB (use [a-z][a-z0-9_]*)" >&2; exit 2 ;;
esac
if [ "$(psql -tA --username "$POSTGRES_USER" --dbname postgres -c "SELECT 1 FROM pg_database WHERE datname = '$DB'")" != "1" ]; then
  psql -v ON_ERROR_STOP=1 -q --username "$POSTGRES_USER" --dbname postgres -c "CREATE DATABASE \"$DB\""
  echo "created database $DB"
fi
sh /opt/smss/service-schemas.sh "$DB"
