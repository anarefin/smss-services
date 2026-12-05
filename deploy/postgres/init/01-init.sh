#!/bin/sh
# Runs once on an empty data volume. One role + one schema per service (D-29);
# no service can read another's schema. Plus databases for Keycloak and Temporal.
set -eu

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname smss <<SQL
REVOKE ALL ON SCHEMA public FROM PUBLIC;
SQL

for svc in aml audit cdc_relay collections compliance_reporting customer_origination documents exceptions_recon finance institution_iam integration_hub loan_servicing migration_service notifications payment_tracker provider_sim rule_engine sector_reports; do
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname smss <<SQL
CREATE ROLE $svc LOGIN PASSWORD '$SERVICE_DB_PASSWORD';
CREATE SCHEMA $svc AUTHORIZATION $svc;
ALTER ROLE $svc SET search_path = $svc;
SQL
done

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" <<SQL
CREATE ROLE keycloak LOGIN PASSWORD '$KEYCLOAK_DB_PASSWORD';
CREATE DATABASE keycloak OWNER keycloak;
CREATE ROLE temporal LOGIN CREATEDB PASSWORD '$TEMPORAL_DB_PASSWORD';
CREATE DATABASE temporal OWNER temporal;
CREATE DATABASE temporal_visibility OWNER temporal;
SQL
