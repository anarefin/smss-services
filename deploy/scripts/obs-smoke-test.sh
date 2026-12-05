#!/usr/bin/env bash
# platform-compose#04 live acceptance test (NFR-OPS-001). Starts, in an isolated Compose project (own volumes,
# shifted host ports), the observability profile, the infrastructure one service needs, the real `aml`
# service built from the template and a busybox "sample-svc" test double (scripts/obs-smoke/) added the way a
# new service is added: one line in bootstrap/services.list. Checks every acceptance criterion, then removes
# the project. Needs docker, curl, jq, openssl and services/aml/build/libs/app.jar (./gradlew :services:aml:bootJar).
#   deploy/scripts/obs-smoke-test.sh
#   SMOKE_KEEP=1 deploy/scripts/obs-smoke-test.sh     # leave the project running (Grafana on :13000)
set -uo pipefail
HERE=$(cd "$(dirname "$0")/.." && pwd)
export COMPOSE_PROJECT_NAME="${SMOKE_PROJECT:-smss-obs-smoke}"
export POSTGRES_HOST_PORT=45432 REPORTING_PG_HOST_PORT=45433 KEYCLOAK_HOST_PORT=48180
export KEYCLOAK_PUBLIC_URL=http://localhost:48180 TEMPORAL_UI_HOST_PORT=48233
export APISIX_HOST_PORT=49080 APISIX_TLS_HOST_PORT=49443 APISIX_ADMIN_HOST_PORT=49180
export VAULT_HOST_PORT=48200 S3_HOST_PORT=49000 S3_CONSOLE_HOST_PORT=49001 REPOSILITE_HOST_PORT=48084
export PROMETHEUS_HOST_PORT=49090 GRAFANA_HOST_PORT=43000
MFI_A=11111111-1111-1111-1111-111111111111 MFI_B=42222222-2222-2222-2222-222222222222
PROM=http://127.0.0.1:$PROMETHEUS_HOST_PORT GRAFANA=http://127.0.0.1:$GRAFANA_HOST_PORT GW=https://localhost:$APISIX_TLS_HOST_PORT

[ -f "$HERE/../services/aml/build/libs/app.jar" ] || { echo "build first: ./gradlew :services:aml:bootJar"; exit 2; }

# The sample service is registered exactly like a template service: one more line in services.list.
WORK=$(mktemp -d "${TMPDIR:-/tmp}/obs-smoke.XXXXXX")
{ cat "$HERE/bootstrap/services.list"; echo sample-svc; } > "$WORK/services.list"
cat > "$WORK/override.yml" <<EOF
services:
  obs-bootstrap:
    volumes: ["$WORK/services.list:/smss/services.list:ro"]
  sample-svc:
    image: busybox:1.37-musl
    mem_limit: 16m
    command: ["sh", "-c", "mkdir -p /www && cp /s/metrics.prom /www/metrics && exec nc -lk -p 8080 -e sh /s/sample-service.sh"]
    volumes: ["$HERE/scripts/obs-smoke:/s:ro"]
    networks: [smss-internal]
    logging: { driver: json-file, options: { labels: "com.docker.compose.service,com.docker.compose.project" } }
  aml:
    env_file: ["$HERE/scripts/obs-smoke/skeleton-no-security.env"]   # skeleton has no ServiceSecurity yet
    environment:
      LOGGING_LEVEL_ORG_SPRINGFRAMEWORK_WEB: DEBUG   # DispatcherServlet logs inside the request
EOF
DC=(docker compose -p "$COMPOSE_PROJECT_NAME" -f "$HERE/docker-compose.yml" -f "$WORK/override.yml" --profile obs)
OBS=(otel-collector prometheus blackbox-exporter prom-label-proxy loki tempo grafana)
START=(postgres keycloak vault vault-bootstrap credentials-init etcd apisix apisix-routes obs-bootstrap "${OBS[@]}" grafana-bootstrap sample-svc aml)

PASS=0; FAIL=0
ok()  { echo "PASS $1"; PASS=$((PASS+1)); }
bad() { echo "FAIL $1${2:+ — $2}"; FAIL=$((FAIL+1)); }
cleanup() { [ "${SMOKE_KEEP:-0}" = 1 ] || "${DC[@]}" down -v --remove-orphans >/dev/null 2>&1; rm -rf "$WORK"; }
trap cleanup EXIT
wait_until() { local secs="$1"; shift; local end=$(( $(date +%s) + secs )); until "$@" >/dev/null 2>&1; do [ "$(date +%s)" -gt "$end" ] && return 1; sleep 3; done; }
promq() { curl -fsS --get --data-urlencode "query=$1" "$PROM/api/v1/query" | jq -r '.data.result[0].value[1] // empty'; }
prom_is() { [ "$(promq "$1")" = "$2" ]; }
# Grafana data source query as a given user (admin or an MFI viewer) -> sorted unique mfi_id values of the result
gq_mfis() { local auth="$1" expr="$2"
  curl -sS -u "$auth" -H 'Content-Type: application/json' "$GRAFANA/api/ds/query" -d "$(jq -nc --arg e "$expr" \
    '{from:"now-5m",to:"now",queries:[{refId:"A",datasource:{uid:"prometheus"},expr:$e,instant:true,range:false}]}')" |
    jq -r '[.results.A.frames[]?.schema.fields[]?.labels.mfi_id // empty] | unique | join(",")'; }
gq_value() { curl -sS -u admin:admin -H 'Content-Type: application/json' "$GRAFANA/api/ds/query" -d "$(jq -nc --arg e "$1" \
    '{from:"now-5m",to:"now",queries:[{refId:"A",datasource:{uid:"prometheus"},expr:$e,instant:true,range:false}]}')" |
    jq -r '.results.A.frames[0].data.values[1][0] // empty'; }
vault_cli() { "${DC[@]}" exec -T -e VAULT_ADDR=http://127.0.0.1:8200 -e VAULT_TOKEN=smss-dev-root vault vault "$@"; }
psql_admin() { "${DC[@]}" exec -T postgres psql -v ON_ERROR_STOP=1 -tA -U postgres -d smss "$@"; }

echo "== starting (project $COMPOSE_PROJECT_NAME)"
"${DC[@]}" up -d --build "${START[@]}" >"$WORK/up.log" 2>&1 || { bad "compose up" "$(tail -5 "$WORK/up.log")"; exit 1; }
deadline=$(( $(date +%s) + ${SMOKE_WAIT_SECONDS:-600} ))
while :; do
  pending=$("${DC[@]}" ps -a --format '{{.Service}} {{.State}} {{.Health}}' | awk '
    $2=="running" && $3!="healthy" && $3!="" {print $1} $2=="created" || $2=="restarting" {print $1}')
  [ -z "$pending" ] && break
  [ "$(date +%s)" -gt "$deadline" ] && { echo "   still not ready: $pending"; break; }
  sleep 5
done

echo "== AC1 collector, Prometheus, Grafana, Loki and Tempo start healthy from the Compose project"
for s in "${OBS[@]}"; do
  h=$("${DC[@]}" ps --format '{{.Health}}' "$s" 2>/dev/null)
  [ "$h" = healthy ] && ok "NFR_OPS_001_AC1 $s healthy" || bad "NFR_OPS_001_AC1 $s healthy" "health=$h"
done
for s in obs-bootstrap grafana-bootstrap; do
  st=$("${DC[@]}" ps -a --format '{{.State}} {{.ExitCode}}' "$s" 2>/dev/null)
  [ "$st" = "exited 0" ] && ok "NFR_OPS_001_AC1 one-shot $s exited 0" || bad "NFR_OPS_001_AC1 one-shot $s" "$st"
done

echo "== AC2 every service from the template is scraped for health, readiness and metrics, no extra configuration"
targets=$(curl -fsS "$PROM/api/v1/targets")
for svc in $(grep -v '^#' "$WORK/services.list"); do
  n=$(jq --arg s "$svc" '[.data.activeTargets[] | select(.labels.service==$s and (.labels.job | test("^smss-(metrics|readiness|health)$"))) | .labels.job] | unique | length' <<<"$targets")
  [ "$n" = 3 ] && ok "NFR_OPS_001_AC2 $svc has metrics, readiness and health targets" || bad "NFR_OPS_001_AC2 $svc targets" "$n jobs"
done
for svc in aml sample-svc; do
  wait_until 180 prom_is "smss:service_metrics_up{service=\"$svc\"}" 1 && ok "NFR_OPS_001_AC2 $svc metrics scraped (up 1)" || bad "NFR_OPS_001_AC2 $svc metrics" "$(promq "up{job=\"smss-metrics\",service=\"$svc\"}")"
  wait_until 120 prom_is "smss:service_ready{service=\"$svc\"}" 1 && ok "NFR_OPS_001_AC2 $svc readiness probed (ready 1)" || bad "NFR_OPS_001_AC2 $svc readiness" "$(promq "probe_success{job=\"smss-readiness\",service=\"$svc\"}")"
  wait_until 60 prom_is "smss:service_healthy{service=\"$svc\"}" 1 && ok "NFR_OPS_001_AC2 $svc health probed (healthy 1)" || bad "NFR_OPS_001_AC2 $svc health"
done
prom_is 'up{job="smss-metrics",service="finance"}' 0 && ok "NFR_OPS_001_AC2 a service that is not running shows as down" || bad "NFR_OPS_001_AC2 finance down"

echo "== AC3 logs reach Loki with the trace ID; one trace runs from APISIX into the service in Tempo"
SEC=$(vault_cli kv get -field=oauth2.client-secret secret/smss/aml 2>/dev/null)
TOKEN=$(curl -fsS -d grant_type=client_credentials -d client_id=aml --data-urlencode client_secret="$SEC" \
  "$KEYCLOAK_PUBLIC_URL/realms/smss/protocol/openid-connect/token" | jq -r .access_token)
TID=$(openssl rand -hex 16); PSID=$(openssl rand -hex 8)
code=$(curl -ks -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $TOKEN" -H "traceparent: 00-$TID-$PSID-01" "$GW/api/aml/v1/obs-smoke")
[[ "$code" =~ ^[2-4] && "$code" != 401 && "$code" != 429 ]] && ok "NFR_OPS_001_AC3 request routed through APISIX to aml (HTTP $code)" || bad "NFR_OPS_001_AC3 routed request" "HTTP $code"
trace_services() { curl -fsS -u admin:admin "$GRAFANA/api/datasources/proxy/uid/tempo/api/traces/$TID" |
  jq -r '[.batches[]?.resource.attributes[]? | select(.key=="service.name") | .value.stringValue] | unique | join(",")'; }
has_both() { local s; s=$(trace_services); [[ ",$s," == *",apisix,"* && ",$s," == *",aml,"* ]]; }
if wait_until 90 has_both; then ok "NFR_OPS_001_AC3 trace $TID in Tempo spans apisix -> aml"; else bad "NFR_OPS_001_AC3 trace in Tempo" "services: $(trace_services)"; fi
loki() { curl -fsS -u admin:admin --get --data-urlencode "query=$1" --data-urlencode "start=$(( $(date +%s) - 600 ))000000000" \
  "$GRAFANA/api/datasources/proxy/uid/loki/loki/api/v1/query_range"; }
loki_by_trace() { [ "$(loki "{service_name=\"aml\"} | trace_id=\"$TID\"" | jq '[.data.result[].values[]] | length')" -gt 0 ]; }
if wait_until 90 loki_by_trace; then ok "NFR_OPS_001_AC3 aml log lines found in Loki by trace_id $TID"; else bad "NFR_OPS_001_AC3 Loki by trace_id"; fi
lines=$(loki '{service_name="aml"} |= "/api/aml/v1/obs-smoke"')
total=$(jq '[.data.result[].values[]] | length' <<<"$lines")
tagged=$(jq --arg t "$TID" '[.data.result[] | select(.stream.trace_id==$t) | .values[]] | length' <<<"$lines")
[ "$total" -gt 0 ] && [ "$total" = "$tagged" ] && ok "NFR_OPS_001_AC3 every request log line carries the trace ID ($tagged/$total)" || bad "NFR_OPS_001_AC3 trace ID on every line" "$tagged/$total"

echo "== AC4 dashboards per service and per MFI, provisioned as code, with the business KPIs"
uids=$(curl -fsS -u admin:admin "$GRAFANA/api/search?type=dash-db" | jq -r '[.[].uid] | sort | join(",")')
for u in smss-mfi-kpis smss-service smss-services-overview; do
  [[ ",$uids," == *",$u,"* ]] && ok "NFR_OPS_001_AC4 dashboard $u provisioned" || bad "NFR_OPS_001_AC4 dashboard $u" "$uids"
done
kpis_scraped() { [ "$(promq 'count(smss_postings_pending)')" = 2 ]; }
wait_until 120 kpis_scraped || bad "NFR_OPS_001_AC4 KPI series scraped from sample-svc"
dash_exprs() { curl -fsS -u "$1" -H "X-Grafana-Org-Id: ${3:-1}" "$GRAFANA/api/dashboards/uid/$2" | jq -r '.dashboard.panels[].targets[].expr'; }
for k in smss_receipts_total smss_postings_pending smss_exceptions_open; do
  dash_exprs admin:admin smss-service | grep -q "$k" && dash_exprs admin:admin smss-mfi-kpis | grep -q "$k" \
    && ok "NFR_OPS_001_AC4 service and MFI dashboards show $k" || bad "NFR_OPS_001_AC4 $k on dashboards"
done
expr=$(dash_exprs admin:admin smss-service | grep 'smss_postings_pending' | head -1 | sed 's/\$service/sample-svc/g')
[ "$(gq_value "$expr")" = 14 ] && ok "NFR_OPS_001_AC4 service dashboard: pending postings of sample-svc = 14" || bad "NFR_OPS_001_AC4 service KPI" "$(gq_value "$expr")"

echo "== AC5 per-MFI dashboards show only the selected MFI; an MFI viewer cannot select another MFI"
expr=$(dash_exprs admin:admin smss-mfi-kpis | grep 'smss_postings_pending' | head -1)
m=$(gq_mfis admin:admin "${expr//\$mfi_id/$MFI_A}")
[ "$m" = "$MFI_A" ] && ok "NFR_OPS_001_AC5 platform MFI dashboard with MFI A selected shows only MFI A" || bad "NFR_OPS_001_AC5 selected MFI only" "$m"
V=mfi-demo-a-viewer:smss-dev-viewer
orgs=$(curl -fsS -u "$V" "$GRAFANA/api/user/orgs" | jq -r '[.[].name] | join(",")')
[ "$orgs" = "MFI demo-a" ] && ok "NFR_OPS_001_AC5 MFI A viewer belongs only to organisation MFI demo-a" || bad "NFR_OPS_001_AC5 viewer orgs" "$orgs"
vorg=$(curl -fsS -u "$V" "$GRAFANA/api/user" | jq -r .orgId)
dash_exprs "$V" smss-mfi-kpis "$vorg" | grep -q smss_receipts_total && ok "NFR_OPS_001_AC5 MFI A viewer sees the MFI KPI dashboard" || bad "NFR_OPS_001_AC5 viewer dashboard"
choices=$(curl -fsS -u "$V" "$GRAFANA/api/datasources/uid/prometheus/resources/api/v1/label/mfi_id/values" | jq -r '.data | join(",")')
[ "$choices" = "$MFI_A" ] && ok "NFR_OPS_001_AC5 MFI selector offers MFI A only" || bad "NFR_OPS_001_AC5 selector values" "$choices"
m=$(gq_mfis "$V" 'sum by (mfi_id) (smss_postings_pending)')
[ "$m" = "$MFI_A" ] && ok "NFR_OPS_001_AC5 unfiltered query as MFI A viewer returns MFI A only" || bad "NFR_OPS_001_AC5 enforced MFI" "$m"
m=$(gq_mfis "$V" "sum by (mfi_id) (smss_postings_pending{mfi_id=\"$MFI_B\"})")
[ -z "$m" ] && ok "NFR_OPS_001_AC5 MFI A viewer selecting MFI B gets no data" || bad "NFR_OPS_001_AC5 other MFI leaked" "$m"
code=$(curl -s -o /dev/null -w '%{http_code}' -u "$V" -X POST "$GRAFANA/api/user/using/1")
[ "$code" != 200 ] && ok "NFR_OPS_001_AC5 MFI A viewer cannot switch to the platform organisation (HTTP $code)" || bad "NFR_OPS_001_AC5 org switch" "$code"
code=$(curl -s -o /dev/null -w '%{http_code}' -u "$V" -H 'X-Grafana-Org-Id: 1' "$GRAFANA/api/dashboards/uid/smss-mfi-kpis")
[ "$code" != 200 ] && ok "NFR_OPS_001_AC5 MFI A viewer cannot open the all-MFI dashboard (HTTP $code)" || bad "NFR_OPS_001_AC5 all-MFI dashboard" "$code"

echo "== AC6 Test NFR-OPS-001: a sample service's readiness fails -> dashboard and Prometheus target show it down"
"${DC[@]}" exec -T sample-svc touch /www/notready
if wait_until 90 prom_is 'probe_success{job="smss-readiness",service="sample-svc"}' 0; then
  ok "NFR_OPS_001_AC6 Prometheus readiness target of sample-svc: probe_success 0"; else bad "NFR_OPS_001_AC6 Prometheus readiness target"; fi
wait_until 60 prom_is 'smss:service_status{service="sample-svc"}' 0
expr=$(dash_exprs admin:admin smss-services-overview | head -1)
v=$(curl -sS -u admin:admin -H 'Content-Type: application/json' "$GRAFANA/api/ds/query" -d "$(jq -nc --arg e "$expr" \
  '{from:"now-5m",to:"now",queries:[{refId:"A",datasource:{uid:"prometheus"},expr:$e,instant:true,range:false,legendFormat:"{{service}}"}]}')" |
  jq -r '.results.A.frames[] | select(.schema.fields[1].labels.service=="sample-svc") | .data.values[1][0]')
[ "$v" = 0 ] && ok "NFR_OPS_001_AC6 services overview dashboard shows sample-svc DOWN (0)" || bad "NFR_OPS_001_AC6 dashboard" "value=$v"
"${DC[@]}" exec -T sample-svc rm -f /www/notready
wait_until 90 prom_is 'smss:service_ready{service="sample-svc"}' 1 && ok "NFR_OPS_001_AC6 sample-svc back to ready" || bad "NFR_OPS_001_AC6 recovery"
# the same with the real Spring Boot service: its database login fails -> readiness (includes db) goes DOWN
psql_admin -c "ALTER ROLE aml NOLOGIN" -c "SELECT count(pg_terminate_backend(pid)) FROM pg_stat_activity WHERE usename='aml'" >/dev/null
if wait_until 150 prom_is 'smss:service_ready{service="aml"}' 0; then ok "NFR_OPS_001_AC6 aml readiness fails without its database -> ready 0"
else bad "NFR_OPS_001_AC6 aml readiness" "$(promq 'probe_success{job="smss-readiness",service="aml"}')"; fi
prom_is 'smss:service_metrics_up{service="aml"}' 1 && ok "NFR_OPS_001_AC6 aml process still up (metrics) while not ready" || bad "NFR_OPS_001_AC6 aml metrics while not ready"
psql_admin -c "ALTER ROLE aml LOGIN" >/dev/null

echo "== result: $PASS passed, $FAIL failed"
[ "$FAIL" = 0 ]
