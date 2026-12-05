#!/usr/bin/env bash
# platform-compose#07 – per-MFI status page, incident notices, planned maintenance (NFR-OPS-003, NFR-AVL-002).
#
# Static stage (seconds; python3, jq, docker compose for `config` only — nothing is started):
#   - unit tests deploy/statuspage/test_statuspage.py: component health from Prometheus, MFI sees only its own and
#     platform-wide notices, SSE operations create/update/close incidents with timeline + evidence, RS256 JWT
#     verification, Idempotency-Key, problem+json, maintenance refused under the notice period or outside the
#     configured window, HTML page without any external reference;
#   - Compose model for every profile: statuspage on internal networks only, no published port, hard mem_limit,
#     no host other than the Compose network configured (JWT_ISSUER is the token's iss claim, not a connection); the maintenance window is unset by default (open question);
#   - APISIX routes.sh registers /api/status/* with openid-connect; no-egress-test.sh covers the status page.
# Live stage (STATUSPAGE_LIVE=1; for the orchestrator): runs against an ALREADY RUNNING project with profile obs
#   (STATUSPAGE_PROJECT, default smss). It starts and stops nothing and never runs `down`.
#   - the statuspage container is healthy; from inside it every internet target is refused while Prometheus
#     and Keycloak's JWKS answer (INT-005), and component health is read from Prometheus;
#   - through APISIX: no token -> 401; a service token without mfi_id or SSE role -> 403 NO_TENANT
#     (the status page verified the real Keycloak signature).
#
#   deploy/scripts/statuspage-test.sh                                    # static only
#   STATUSPAGE_LIVE=1 STATUSPAGE_PROJECT=smss deploy/scripts/statuspage-test.sh
# Exit code 0 = pass.
set -uo pipefail
HERE=$(cd "$(dirname "$0")/.." && pwd)
PASS=0; FAIL=0
ok()  { echo "PASS $1"; PASS=$((PASS+1)); }
bad() { echo "FAIL $1${2:+ — $2}"; FAIL=$((FAIL+1)); [ -n "${3:-}" ] && printf '%s\n' "$3" | sed 's/^/     /' | tail -25; }

echo "== static: unit tests"
if out=$(python3 -m unittest discover -s "$HERE/statuspage" -p 'test_*.py' 2>&1); then
  ok "NFR_OPS_003 NFR_AVL_002 status page unit tests ($(grep -o 'Ran [0-9]* tests' <<<"$out"))"
else bad "NFR_OPS_003 NFR_AVL_002 status page unit tests" "" "$out"; fi

echo "== static: Compose model"
for f in "$HERE"/profiles/*.env; do
  profile=$(basename "$f" .env)
  cfg=$(docker compose --env-file "$f" -f "$HERE/docker-compose.yml" --profile obs config --format json 2>/dev/null) \
    || { bad "NFR_OPS_003 [$profile] compose config" "invalid"; continue; }
  if jq -e '.networks as $all | .services.statuspage as $s | $s != null and $s.build == null
      and (($s.networks|keys) as $n | ($n|length) > 0 and all($n[]; $all[.].internal == true))
      and (($s.ports // []) | length) == 0' <<<"$cfg" >/dev/null; then
    ok "INT_005 [$profile] statuspage only on internal networks, no published port"
  else bad "INT_005 [$profile] statuspage networks/ports" "$(jq -c '.services.statuspage|{networks,ports}' <<<"$cfg")"; fi
  mem=$(jq -r '.services.statuspage.mem_limit // empty' <<<"$cfg")
  [ -n "$mem" ] && [ "$mem" -le $((64*1024*1024)) ] 2>/dev/null && ok "PC07 [$profile] statuspage hard mem_limit $mem bytes" \
    || bad "PC07 [$profile] statuspage mem_limit" "$mem"
  hosts=$(jq -r '.services.statuspage.environment | to_entries[] | select(.key != "JWT_ISSUER") | .value | strings | scan("https?://([^/:]+)") | .[0]' <<<"$cfg" | sort -u | tr '\n' ' ')
  external=""
  for h in $hosts; do case "$h" in prometheus|keycloak) ;; *) external="$external $h" ;; esac; done
  [ -z "$external" ] && ok "INT_005 [$profile] statuspage talks only to Compose hosts ($hosts)" \
    || bad "INT_005 [$profile] statuspage configured with outside hosts" "$external"
  w=$(jq -r '.services.statuspage.environment | "\(.SMSS_MAINTENANCE_WINDOW_START_EAT)-\(.SMSS_MAINTENANCE_WINDOW_END_EAT) \(.SMSS_MAINTENANCE_NOTICE_DAYS)"' <<<"$cfg")
  if grep -q '^SMSS_MAINTENANCE_WINDOW_' "$f"; then
    ok "NFR_AVL_002 [$profile] maintenance window set by the profile: $w"
  else
    [ "$w" = "- 5" ] && ok "NFR_AVL_002 [$profile] no window reading chosen (open question): announcements refused; notice 5 days" \
      || bad "NFR_AVL_002 [$profile] maintenance defaults" "$w"
  fi
done
grep -q 'OPEN-QUESTIONS.md' <(sed -n '/^  statuspage:/,/^  [a-z-]*:   #/p' "$HERE/docker-compose.yml") \
  && ok "NFR_AVL_002 shipped config flags the window open question" || bad "NFR_AVL_002 open-question comment missing"
grep -qF '\"uri\": \"/api/status/*\"' "$HERE/apisix/routes.sh" && grep -q 'statuspage:8080' "$HERE/apisix/routes.sh" \
  && ok "NFR_OPS_003 APISIX route /api/status/* -> statuspage:8080" || bad "NFR_OPS_003 APISIX route"
sed -n '/routes\/statuspage/,/^echo/p' "$HERE/apisix/routes.sh" | grep -q '"bearer_only\\": true' \
  && ok "NFR_OPS_003 the status page route requires a Keycloak bearer token at the gateway" || bad "NFR_OPS_003 route auth"
grep -q 'EXTRA_WORKLOADS="statuspage"' "$HERE/scripts/no-egress-test.sh" \
  && ok "INT_005 no-egress-test.sh holds the status page to the workload rule" || bad "INT_005 no-egress coverage"

if [ "${STATUSPAGE_LIVE:-0}" != 1 ]; then
  echo "== static only: $PASS passed, $FAIL failed"; [ "$FAIL" -eq 0 ]; exit
fi

# ─────────────────── live stage: an already running project; nothing is started or removed ───────────────────
PROJECT="${STATUSPAGE_PROJECT:-smss}"
DC=(docker compose -p "$PROJECT" -f "$HERE/docker-compose.yml" --profile obs)
GW="https://localhost:${APISIX_TLS_HOST_PORT:-9443}"
KC="${KEYCLOAK_PUBLIC_URL:-http://localhost:8180}"
echo "== live: project $PROJECT"
[ "$("${DC[@]}" ps --format '{{.Health}}' statuspage 2>/dev/null)" = healthy ] && ok "PC07 statuspage container healthy" \
  || { bad "PC07 statuspage not healthy in project $PROJECT" "start it: docker compose -p $PROJECT --profile obs up -d statuspage"; echo "$PASS passed, $FAIL failed"; exit 1; }
inside() { "${DC[@]}" exec -T statuspage python -c "$1" 2>&1; }
out=$(inside '
import socket
for hp in ["1.1.1.1:443", "8.8.8.8:53", "example.com:443", "registry-1.docker.io:443", "prometheus:9090", "keycloak:8080"]:
    h, p = hp.rsplit(":", 1)
    try:
        socket.create_connection((h, int(p)), timeout=3).close(); print("OPEN", hp)
    except OSError:
        print("SHUT", hp)')
for t in 1.1.1.1:443 8.8.8.8:53 example.com:443 registry-1.docker.io:443; do
  grep -qx "SHUT $t" <<<"$out" && ok "INT_005 statuspage egress to $t refused" || bad "INT_005 statuspage egress to $t" "$out"
done
for t in prometheus:9090 keycloak:8080; do
  grep -qx "OPEN $t" <<<"$out" && ok "NFR_OPS_003 statuspage reaches $t inside the Compose network" || bad "NFR_OPS_003 statuspage -> $t" "$out"
done
out=$(inside 'import sys; sys.path.insert(0, "/app"); import statuspage as s
h = s.prometheus_health(s.prometheus_query("http://prometheus:9090"))(); print("NONE" if h is None else sorted(h))')
[[ "$out" != *NONE* && "$out" == \[* ]] && ok "NFR_OPS_003 component health read from Prometheus: $out" || bad "NFR_OPS_003 health from Prometheus" "$out"
code=$(curl -ks -o /dev/null -w '%{http_code}' "$GW/api/status/v1/status")
[ "$code" = 401 ] && ok "NFR_OPS_003 gateway refuses the status page without a token (401)" || bad "NFR_OPS_003 no-token call" "HTTP $code"
SEC=$("${DC[@]}" exec -T -e VAULT_ADDR=http://127.0.0.1:8200 -e VAULT_TOKEN="${VAULT_ROOT_TOKEN:-smss-dev-root}" vault \
  vault kv get -field=oauth2.client-secret secret/smss/aml 2>/dev/null)
TOKEN=$(curl -fsS -d grant_type=client_credentials -d client_id=aml --data-urlencode client_secret="$SEC" \
  "$KC/realms/smss/protocol/openid-connect/token" | jq -r .access_token)
body=$(curl -ks -H "Authorization: Bearer $TOKEN" "$GW/api/status/v1/status")
[ "$(jq -r .code <<<"$body" 2>/dev/null)" = NO_TENANT ] \
  && ok "NFR_OPS_003 a verified token without mfi_id or SSE role sees nothing (403 NO_TENANT)" || bad "NFR_OPS_003 service token" "$body"
echo "== result: $PASS passed, $FAIL failed"
[ "$FAIL" -eq 0 ]
