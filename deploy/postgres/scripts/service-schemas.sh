#!/bin/sh
# Creates one non-superuser LOGIN role per service (cluster-wide, once) and one schema per service
# owned by that role inside database $1 (D-29). Roles never get SUPERUSER, BYPASSRLS, CREATEDB or
# CREATEROLE (FR-PLT-011): RLS with FORCE ROW LEVEL SECURITY therefore applies to them.
# Used by init/01-init.sh for the shared database and by create-mfi-database.sh for level 3 MFIs.
# Idempotent. Needs POSTGRES_USER and SERVICE_DB_PASSWORD.
set -eu
DB="$1"
SERVICES_FILE="${SERVICES_FILE:-/opt/smss/services.list}"
SCRIPTS_DIR="$(cd "$(dirname "$0")" && pwd)"
PSQL="psql -v ON_ERROR_STOP=1 -q --username $POSTGRES_USER"

$PSQL --dbname "$DB" -c "REVOKE ALL ON SCHEMA public FROM PUBLIC; REVOKE ALL ON DATABASE \"$DB\" FROM PUBLIC;"

for svc in $(grep -v '^#' "$SERVICES_FILE" | tr '-' '_'); do
  $PSQL --dbname "$DB" <<SQL
DO \$\$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '$svc') THEN
    CREATE ROLE $svc LOGIN PASSWORD '$SERVICE_DB_PASSWORD';
  END IF;
END \$\$;
ALTER ROLE $svc NOSUPERUSER NOBYPASSRLS NOCREATEDB NOCREATEROLE NOREPLICATION INHERIT;
ALTER ROLE $svc SET search_path = $svc;
GRANT CONNECT ON DATABASE "$DB" TO $svc;
CREATE SCHEMA IF NOT EXISTS $svc AUTHORIZATION $svc;
REVOKE ALL ON SCHEMA $svc FROM PUBLIC;
SQL
  # Chassis maintenance role and its SECURITY DEFINER functions (CR #13): the SQL is generated from
  # MaintenanceRole.provisioningSql (generate-maintenance-sql.sh), repeatable, applied as the superuser
  # before any Flyway migration of the service (the service role has no CREATEROLE).
  MAINT_SQL="$SCRIPTS_DIR/generated/maintenance-$svc.sql"
  if [ ! -f "$MAINT_SQL" ]; then
    echo "missing $MAINT_SQL: run deploy/postgres/scripts/generate-maintenance-sql.sh" >&2
    exit 1
  fi
  $PSQL --dbname "$DB" -f "$MAINT_SQL"
done
echo "service roles, schemas and maintenance roles ready in database $DB"
