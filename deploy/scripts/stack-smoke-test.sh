#!/usr/bin/env bash
# platform-compose#02 live acceptance test: starts the infrastructure of the Compose project in an
# isolated project (own volumes, shifted host ports), checks every acceptance criterion against the
# running containers, then removes it. Needs docker, curl, jq, openssl on the host.
#   deploy/scripts/stack-smoke-test.sh            # infra only
#   SMOKE_AV=1 deploy/scripts/stack-smoke-test.sh # + ClamAV (profile av, +1.5 GB)
#   SMOKE_KEEP=1 ...                              # leave the smoke project running for inspection
set -uo pipefail
HERE=$(cd "$(dirname "$0")/.." && pwd)
export COMPOSE_PROJECT_NAME="${SMOKE_PROJECT:-smss-smoke}"
export POSTGRES_HOST_PORT=15432 REPORTING_PG_HOST_PORT=15433 KEYCLOAK_HOST_PORT=18180
export KEYCLOAK_PUBLIC_URL=http://localhost:18180 TEMPORAL_UI_HOST_PORT=18233
export APISIX_HOST_PORT=19080 APISIX_TLS_HOST_PORT=19443 APISIX_ADMIN_HOST_PORT=19180
export VAULT_HOST_PORT=18200 S3_HOST_PORT=19000 S3_CONSOLE_HOST_PORT=19001 REPOSILITE_HOST_PORT=18084
export RATE_LIMIT_USER_PER_WINDOW=5 RATE_LIMIT_MFI_PER_WINDOW=8 RATE_LIMIT_WINDOW_SECONDS=300
DC=(docker compose -p "$COMPOSE_PROJECT_NAME" -f "$HERE/docker-compose.yml")
[ "${SMOKE_AV:-0}" = 1 ] && DC+=(--profile av)
INFRA=(postgres reporting-postgres keycloak temporal temporal-ui etcd apisix apisix-routes vault vault-bootstrap
       objectstore objectstore-bootstrap reposilite credentials-init)
[ "${SMOKE_AV:-0}" = 1 ] && INFRA+=(clamav)

PASS=0; FAIL=0
ok()   { echo "PASS $1"; PASS=$((PASS+1)); }
bad()  { echo "FAIL $1${2:+ — $2}"; FAIL=$((FAIL+1)); }
check() { local name="$1"; shift; if "$@" >/dev/null 2>&1; then ok "$name"; else bad "$name"; fi; }
cleanup() { [ "${SMOKE_KEEP:-0}" = 1 ] || "${DC[@]}" down -v --remove-orphans >/dev/null 2>&1; }
trap cleanup EXIT

psql_admin() { "${DC[@]}" exec -T postgres psql -v ON_ERROR_STOP=1 -tA -U postgres "$@"; }
psql_as()    { local role="$1" db="$2"; shift 2
               "${DC[@]}" exec -T -e PGPASSWORD=smss_dev postgres psql -v ON_ERROR_STOP=1 -tA -h 127.0.0.1 -U "$role" -d "$db" "$@"; }
vault_cli()  { "${DC[@]}" exec -T -e VAULT_ADDR=http://127.0.0.1:8200 -e VAULT_TOKEN=smss-dev-root vault vault "$@"; }
jwt_claims() { local p; p=$(cut -d. -f2 <<<"$1" | tr '_-' '/+'); while [ $(( ${#p} % 4 )) -ne 0 ]; do p="$p="; done; base64 -d <<<"$p" 2>/dev/null; }
token_for_client() { curl -fsS -d grant_type=client_credentials -d client_id="$1" --data-urlencode client_secret="$2" \
  "$KEYCLOAK_PUBLIC_URL/realms/smss/protocol/openid-connect/token" | jq -r .access_token; }
GW="https://localhost:$APISIX_TLS_HOST_PORT"

echo "== starting infrastructure (project $COMPOSE_PROJECT_NAME)"
"${DC[@]}" up -d "${INFRA[@]}" >/dev/null 2>&1 || bad "compose up" "see: docker compose -p $COMPOSE_PROJECT_NAME logs"
# `up --wait` treats an exited one-shot as failure, so wait here: long-running healthy, one-shots exited.
deadline=$(( $(date +%s) + ${SMOKE_WAIT_SECONDS:-600} ))
while :; do
  pending=$("${DC[@]}" ps -a --format '{{.Service}} {{.State}} {{.Health}}' | awk '
    $2=="running" && $3!="healthy" {print $1} $2=="created" || $2=="restarting" {print $1}')
  [ -z "$pending" ] && break
  [ "$(date +%s)" -gt "$deadline" ] && { echo "   still not ready: $pending"; break; }
  sleep 5
done

echo "== AC1 every D-14 infrastructure container healthy, within the dev budget"
for s in postgres reporting-postgres keycloak temporal temporal-ui etcd apisix vault objectstore reposilite $([ "${SMOKE_AV:-0}" = 1 ] && echo clamav); do
  h=$("${DC[@]}" ps --format '{{.Health}}' "$s" 2>/dev/null)
  [ "$h" = healthy ] && ok "PC02_AC1 $s healthy" || bad "PC02_AC1 $s healthy" "health=$h"
done
for s in credentials-init vault-bootstrap objectstore-bootstrap apisix-routes; do
  code=$("${DC[@]}" ps -a --format '{{.State}} {{.ExitCode}}' "$s" 2>/dev/null)
  [ "$code" = "exited 0" ] && ok "PC02_AC1 one-shot $s exited 0" || bad "PC02_AC1 one-shot $s exited 0" "exit=$code"
done
used=$(docker stats --no-stream --format '{{.Name}} {{.MemUsage}}' | grep "^$COMPOSE_PROJECT_NAME-" | awk '{print $2}' |
  python3 -c 'import sys,re
u={"B":1,"KiB":2**10,"MiB":2**20,"GiB":2**30}
t=0
for l in sys.stdin:
  m=re.match(r"([\d.]+)(\w+)",l.strip()); t+=float(m.group(1))*u[m.group(2)]
print(int(t/2**20))')
echo "   infrastructure memory in use: ${used} MiB"
[ "${used:-99999}" -lt 4096 ] && ok "PC02_AC1 infra uses < 4 GiB (16 GB budget incl. 18 services x 320 MB)" || bad "PC02_AC1 memory" "${used} MiB"

echo "== AC2 Keycloak realm: role templates and a client-credentials client per service"
roles=$(curl -fsS -d grant_type=password -d client_id=admin-cli -d username=admin -d password=admin \
  "$KEYCLOAK_PUBLIC_URL/realms/master/protocol/openid-connect/token" | jq -r .access_token)
ADMIN_TOKEN="$roles"
rl=$(curl -fsS -H "Authorization: Bearer $ADMIN_TOKEN" "$KEYCLOAK_PUBLIC_URL/admin/realms/smss/roles" | jq -r '.[].name')
for r in field-officer branch-manager accountant credit-approver finance-lead compliance-officer mlro mfi-admin internal-auditor smss-service; do
  grep -qx "$r" <<<"$rl" && ok "PC02_AC2 role template $r" || bad "PC02_AC2 role template $r"
done
for svc in $(grep -v '^#' "$HERE/bootstrap/services.list"); do
  sec=$(vault_cli kv get -field=oauth2.client-secret "secret/smss/$svc" 2>/dev/null)
  tok=$(token_for_client "$svc" "$sec" 2>/dev/null)
  if [ -n "$tok" ] && [ "$tok" != null ]; then
    c=$(jwt_claims "$tok")
    if jq -e --arg iss "$KEYCLOAK_PUBLIC_URL/realms/smss" '.iss==$iss and (.roles|index("smss-service")) and (.aud|tostring|test("smss"))' <<<"$c" >/dev/null; then
      ok "PC02_AC2 $svc obtains a service JWT (client credentials from Vault)"
    else bad "PC02_AC2 $svc JWT claims" "$c"; fi
  else bad "PC02_AC2 $svc obtains a service JWT"; fi
done

echo "== AC3 database bootstrap: schema + non-superuser role per service, no BYPASSRLS, level 3 database"
n=$(psql_admin -d smss -c "SELECT count(*) FROM pg_roles r JOIN pg_namespace n ON n.nspname=r.rolname AND n.nspowner=r.oid WHERE NOT r.rolsuper AND NOT r.rolbypassrls AND NOT r.rolcreaterole AND NOT r.rolcreatedb AND r.rolname NOT LIKE '%\_maintenance'")
[ "$n" = 18 ] && ok "PC02_AC3 18 service roles own their schema, none SUPERUSER/BYPASSRLS" || bad "PC02_AC3 roles/schemas" "got $n"
# CHANGE-REQUESTS #13: each service also gets a NOLOGIN <svc>_maintenance role owning the schema that holds the
# smss-chassis SECURITY DEFINER retention/sweep functions.
n=$(psql_admin -d smss -c "SELECT count(*) FROM pg_roles r JOIN pg_namespace n ON n.nspname=r.rolname AND n.nspowner=r.oid WHERE r.rolname LIKE '%\_maintenance' AND NOT r.rolcanlogin AND NOT r.rolsuper AND NOT r.rolbypassrls")
[ "$n" = 18 ] && ok "PC02_AC3 CR13 18 NOLOGIN maintenance roles own their schema, none SUPERUSER/BYPASSRLS" || bad "PC02_AC3 maintenance roles" "got $n"
check "PC02_AC3 FR-PLT-011 no service role has BYPASSRLS" test "$(psql_admin -d smss -c "SELECT count(*) FROM pg_roles WHERE rolname IN ($(grep -v '^#' "$HERE/bootstrap/services.list" | tr '-' '_' | sed "s/.*/'&'/" | paste -sd, -)) AND rolbypassrls")" = 0
if psql_as aml smss -c "CREATE TABLE finance.intruder(id int)" >/dev/null 2>&1; then bad "PC02_AC3 aml cannot write finance schema"; else ok "PC02_AC3 aml cannot write finance schema"; fi
rls=$(psql_as aml smss <<'SQL'
DROP TABLE IF EXISTS smoke_rls;
CREATE TABLE smoke_rls(id int, mfi_id uuid NOT NULL);
ALTER TABLE smoke_rls ENABLE ROW LEVEL SECURITY;
ALTER TABLE smoke_rls FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant ON smoke_rls USING (mfi_id = nullif(current_setting('app.mfi_id', true), '')::uuid);
SET app.mfi_id = '11111111-1111-1111-1111-111111111111';
INSERT INTO smoke_rls VALUES (1, '11111111-1111-1111-1111-111111111111');
RESET app.mfi_id;
SELECT count(*) FROM smoke_rls;
SQL
)
[ "$(tail -1 <<<"$rls")" = 0 ] && ok "PC02_AC3 FORCE RLS applies to the owning service role (no tenant -> zero rows)" || bad "PC02_AC3 RLS" "$rls"
"${DC[@]}" exec -T postgres sh /opt/smss/create-mfi-database.sh smss_mfi_smoke >/dev/null 2>&1
n=$(psql_admin -d smss_mfi_smoke -c "SELECT count(*) FROM pg_namespace n JOIN pg_roles r ON r.oid=n.nspowner AND r.rolname=n.nspname WHERE r.rolname NOT LIKE '%\_maintenance'")
[ "$n" = 18 ] && ok "PC02_AC3 level 3 MFI database has the 18 service schemas" || bad "PC02_AC3 level 3 database" "got $n"
check "PC02_AC3 service role can use its schema in the level 3 database" psql_as loan_servicing smss_mfi_smoke -c "CREATE TABLE t(id int); DROP TABLE t;"

echo "== AC4 Vault: per-service secrets and field-encryption keys"
check "PC02_AC4 secret/smss/finance has DB and client credentials" vault_cli kv get -field=db.username secret/smss/finance
check "PC02_AC4 shared field-encryption config" vault_cli kv get -field=encryption-key secret/smss/shared/field-encryption
ct=$(vault_cli write -field=ciphertext transit/encrypt/smss-field-encryption plaintext="$(printf 19800101-12345-00001-23 | base64)" 2>/dev/null)
pt=$(vault_cli write -field=plaintext transit/decrypt/smss-field-encryption ciphertext="$ct" 2>/dev/null | base64 -d)
[ "$pt" = 19800101-12345-00001-23 ] && [[ "$ct" == vault:v1:* ]] && ok "PC02_AC4 transit encrypt/decrypt round trip" || bad "PC02_AC4 transit round trip"
h1=$(vault_cli write -field=hmac transit/hmac/smss-field-search input="$(printf 255700000001 | base64)" 2>/dev/null)
h2=$(vault_cli write -field=hmac transit/hmac/smss-field-search input="$(printf 255700000001 | base64)" 2>/dev/null)
[ -n "$h1" ] && [ "$h1" = "$h2" ] && ok "PC02_AC4 keyed hash is deterministic (exact-match search)" || bad "PC02_AC4 keyed hash"
check "PC02_AC4 per-service policy exists" vault_cli policy read smss-customer-origination

echo "== AC5 object store buckets incl. object lock"
s3() { docker run --rm --network "${COMPOSE_PROJECT_NAME}_smss-internal" -e AWS_ACCESS_KEY_ID=smssadmin \
  -e AWS_SECRET_ACCESS_KEY=smssadmin-secret -e AWS_DEFAULT_REGION=us-east-1 amazon/aws-cli:2.43.3 \
  --endpoint-url http://objectstore:9000 s3api "$@"; }
buckets=$(s3 list-buckets --query 'Buckets[].Name' --output text 2>/dev/null)
for b in smss-audit-roots smss-cdc-archive smss-documents smss-reports smss-backups; do
  grep -qw "$b" <<<"$buckets" && ok "PC02_AC5 bucket $b" || bad "PC02_AC5 bucket $b" "$buckets"
done
lock=$(s3 get-object-lock-configuration --bucket smss-audit-roots --output json 2>/dev/null)
jq -e '.ObjectLockConfiguration.ObjectLockEnabled=="Enabled" and .ObjectLockConfiguration.Rule.DefaultRetention.Days>0' <<<"$lock" >/dev/null \
  && ok "PC02_AC5 smss-audit-roots has object lock with default retention" || bad "PC02_AC5 object lock" "$lock"

echo "== AC6 APISIX: TLS, /api/<service>/v1 routes, rate limit per user and per MFI"
subj=$(openssl s_client -connect "localhost:$APISIX_TLS_HOST_PORT" -servername localhost </dev/null 2>/dev/null | openssl x509 -noout -subject 2>/dev/null)
grep -q "CN *= *localhost" <<<"$subj" && ok "PC02_AC6 TLS terminates at APISIX ($subj)" || bad "PC02_AC6 TLS" "$subj"
loc=$(curl -s -o /dev/null -w '%{http_code} %{redirect_url}' "http://localhost:$APISIX_HOST_PORT/api/finance/v1/x")
[[ "$loc" == 301\ https://* || "$loc" == 302\ https://* ]] && ok "PC02_AC6 plain HTTP redirects to HTTPS" || bad "PC02_AC6 redirect" "$loc"
code=$(curl -ks -o /dev/null -w '%{http_code}' "$GW/api/finance/v1/x")
[ "$code" = 401 ] && ok "PC02_AC6 route requires a bearer JWT (401 without)" || bad "PC02_AC6 401 without token" "$code"
code=$(curl -ks -o /dev/null -w '%{http_code}' "$GW/nope/x")
[ "$code" = 404 ] && ok "PC02_AC6 unknown prefix not routed" || bad "PC02_AC6 unknown prefix" "$code"
# keep the fixed rate-limit window from rolling over during the counted requests below
while [ $(( $(date +%s) % RATE_LIMIT_WINDOW_SECONDS )) -gt $(( RATE_LIMIT_WINDOW_SECONDS - 90 )) ]; do sleep 2; done
# routed: the upstream service is not running in this smoke, so APISIX answers 502/503 from the upstream side
SEC=$(vault_cli kv get -field=oauth2.client-secret secret/smss/rule-engine)
T1=$(token_for_client rule-engine "$SEC")
body=$(curl -ks -w ' %{http_code}' -H "Authorization: Bearer $T1" "$GW/api/finance/v1/loans")
[[ "$body" == *" 502" || "$body" == *" 503" || "$body" == *" 504" ]] && ok "PC02_AC6 /api/finance/v1/... routed to finance:8080" || bad "PC02_AC6 routing" "$body"
S2=$(vault_cli kv get -field=oauth2.client-secret secret/smss/audit); T2=$(token_for_client audit "$S2")
# per user: rule-engine already used 1 of 5; requests 2..5 pass, 6th is limited
for i in 2 3 4 5; do curl -ks -o /dev/null -H "Authorization: Bearer $T1" "$GW/api/aml/v1/x"; done
hdr=$(curl -ks -D - -o /dev/null -H "Authorization: Bearer $T1" "$GW/api/aml/v1/x")
if grep -q '^HTTP/[0-9.]* 429' <<<"$hdr" && grep -qi '^retry-after: [1-9]' <<<"$hdr"; then ok "PC02_AC6 per-user limit -> 429 with Retry-After"
else bad "PC02_AC6 per-user 429" "$(head -1 <<<"$hdr")"; fi
code=$(curl -ks -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $T2" "$GW/api/aml/v1/x")
[ "$code" != 429 ] && ok "PC02_AC6 another user is not limited by the first user's budget" || bad "PC02_AC6 user isolation" "$code"
# per MFI: two users of one MFI share the MFI budget (8); each stays under the user budget (5)
ADMIN_TOKEN=$(curl -fsS -d grant_type=password -d client_id=admin-cli -d username=admin -d password=admin \
  "$KEYCLOAK_PUBLIC_URL/realms/master/protocol/openid-connect/token" | jq -r .access_token)   # master tokens live 60 s
KC="$KEYCLOAK_PUBLIC_URL/admin/realms/smss"; AH=(-H "Authorization: Bearer $ADMIN_TOKEN" -H 'Content-Type: application/json')
curl -fsS "${AH[@]}" -X POST "$KC/clients" -d '{"clientId":"smoke-cli","publicClient":true,"directAccessGrantsEnabled":true,"standardFlowEnabled":false,"defaultClientScopes":["smss-tenant"]}' >/dev/null
MFI=22222222-2222-2222-2222-222222222222
for u in smoke-u1 smoke-u2; do
  curl -fsS "${AH[@]}" -X POST "$KC/users" -d "{\"username\":\"$u\",\"enabled\":true,\"email\":\"$u@example.test\",\"firstName\":\"S\",\"lastName\":\"U\",\"emailVerified\":true,\"attributes\":{\"mfi_id\":[\"$MFI\"]},\"credentials\":[{\"type\":\"password\",\"value\":\"smoke-pass\",\"temporary\":false}]}" >/dev/null
done
utok() { curl -fsS -d grant_type=password -d client_id=smoke-cli -d username="$1" -d password=smoke-pass \
  "$KEYCLOAK_PUBLIC_URL/realms/smss/protocol/openid-connect/token" | jq -r .access_token; }
U1=$(utok smoke-u1); U2=$(utok smoke-u2)
jq -e --arg m "$MFI" '.mfi_id==$m' <<<"$(jwt_claims "$U1")" >/dev/null && ok "PC02_AC2 user token carries mfi_id claim" || bad "PC02_AC2 mfi_id claim" "$(jwt_claims "$U1")"
for i in 1 2 3 4; do curl -ks -o /dev/null -H "Authorization: Bearer $U1" "$GW/api/collections/v1/x"; done
for i in 1 2 3 4; do curl -ks -o /dev/null -H "Authorization: Bearer $U2" "$GW/api/collections/v1/x"; done
hdr=$(curl -ks -D - -H "Authorization: Bearer $U2" "$GW/api/collections/v1/x")
if grep -q '^HTTP/[0-9.]* 429' <<<"$hdr" && grep -qi '^retry-after: [1-9]' <<<"$hdr" && grep -q 'per MFI' <<<"$hdr"; then ok "PC02_AC6 per-MFI limit -> 429 with Retry-After"
else bad "PC02_AC6 per-MFI 429" "$(head -1 <<<"$hdr")"; fi

echo "== AC7 a service from the template builds, starts alone against the infrastructure and turns healthy"
if [ -n "${SMOKE_SERVICE:-}" ]; then
  "${DC[@]}" up -d --wait --wait-timeout 300 --no-deps "$SMOKE_SERVICE" >/dev/null 2>&1
  h=$("${DC[@]}" ps --format '{{.Health}}' "$SMOKE_SERVICE")
  [ "$h" = healthy ] && ok "PC02_AC7 $SMOKE_SERVICE healthy on readiness endpoint" || bad "PC02_AC7 $SMOKE_SERVICE healthy" "$h"
else echo "   (skipped: set SMOKE_SERVICE=<service> to start one service; static check in ComposeStackTest)"; fi

echo "== result: $PASS passed, $FAIL failed"
[ "$FAIL" = 0 ]
