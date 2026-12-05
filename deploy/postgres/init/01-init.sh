#!/bin/sh
# Runs once on an empty data volume. One non-superuser role + one schema per service in the shared
# database `smss` (D-29, FR-PLT-011; tenancy levels 1 and 2), plus databases for Keycloak and Temporal.
# Level 3 MFIs get their own database later: /opt/smss/create-mfi-database.sh.
set -eu

sh /opt/smss/service-schemas.sh smss

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" <<SQL
CREATE ROLE keycloak LOGIN NOBYPASSRLS PASSWORD '$KEYCLOAK_DB_PASSWORD';
CREATE DATABASE keycloak OWNER keycloak;
CREATE ROLE temporal LOGIN CREATEDB NOBYPASSRLS PASSWORD '$TEMPORAL_DB_PASSWORD';
CREATE DATABASE temporal OWNER temporal;
CREATE DATABASE temporal_visibility OWNER temporal;
SQL
