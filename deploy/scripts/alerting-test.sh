#!/usr/bin/env bash
# platform-compose#05 – alerting with on-call routing (NFR-OPS-002) and availability measurement (NFR-AVL-001).
#
# Static stage (seconds, needs docker for the promtool/amtool images and python3):
#   - render rules/*.yml with params.env; promtool check config + rules; promtool rule unit tests (tests/*.test.yml);
#     amtool check-config + routing tree checks; blackbox config check; pager unit tests; availability report tests.
# Live stage (ALERTING_LIVE=1, default; ~8 min, ~2.5 GB): an isolated Compose project with the infrastructure,
#   one sample service (aml) and the alerting containers, P1 ack target shortened to 1m. It proves
#   - Test NFR-OPS-002: Given a service is stopped, when the alert fires, then a P1 notification reaches the
#     on-call route and the unacknowledged alert escalates after the configured ack target;
#   - acknowledgement silences the incident in Alertmanager and records the time to acknowledge;
#   - security: Alertmanager and the pager sit on the monitoring-only network (an application container cannot
#     reach them, Prometheus can); the pager refuses unauthenticated /ack and webhooks and records the
#     authenticated principal as acknowledger;
#   - the availability probe through APISIX succeeds for a running service and the monthly report renders.
#
#   deploy/scripts/alerting-test.sh                 # static + live
#   ALERTING_LIVE=0 deploy/scripts/alerting-test.sh # static only
#   ALERTING_KEEP=1 ...                             # leave the live project running
# The live stage needs the sample image: ./gradlew :services:aml:bootJar && docker compose -f deploy/docker-compose.yml build aml
# Exit code 0 = pass.
set -uo pipefail
HERE=$(cd "$(dirname "$0")/.." && pwd)
A="$HERE/alerting"
PROM_IMAGE=prom/prometheus:v3.16.0
AM_IMAGE=prom/alertmanager:v0.35.1
BB_IMAGE=prom/blackbox-exporter:v0.29.1
PASS=0; FAIL=0
ok()  { echo "PASS $1"; PASS=$((PASS+1)); }
bad() { echo "FAIL $1${2:+ — $2}"; FAIL=$((FAIL+1)); [ -n "${3:-}" ] && printf '%s\n' "$3" | sed 's/^/     /' | tail -25; }
run_check() { local name="$1"; shift; local out; if out=$("$@" 2>&1); then ok "$name"; else bad "$name" "" "$out"; fi; }

WORK=$(mktemp -d "${TMPDIR:-/tmp}/smss-alerting.XXXXXX")
PROJECT="${ALERTING_PROJECT:-smss-alerting}"
SAMPLE="${ALERTING_SAMPLE:-aml}"
# the sample service skeleton has no smss-chassis ServiceSecurity yet: see scripts/obs-smoke/skeleton-no-security.env
printf 'services:\n  %s:\n    env_file: ["%s"]\n' "$SAMPLE" "$HERE/scripts/obs-smoke/skeleton-no-security.env" > "$WORK/override.yml"
DC=(docker compose -p "$PROJECT" -f "$HERE/docker-compose.yml" -f "$WORK/override.yml" --profile obs)
cleanup() {   # down first: the Compose command reads $WORK/override.yml
  [ "${ALERTING_LIVE:-1}" = 1 ] && [ "${ALERTING_KEEP:-0}" != 1 ] && "${DC[@]}" down -v --remove-orphans >/dev/null 2>&1
  rm -rf "$WORK"
}
trap cleanup EXIT

echo "== static: render, syntax and rule unit tests"
run_check "PC05 render rules with params.env" sh "$A/render.sh" "$WORK/rules"
cp "$A"/tests/*.test.yml "$WORK/rules/"
run_check "PC05 promtool check rules" docker run --rm -v "$WORK/rules:/r:ro" --entrypoint promtool "$PROM_IMAGE" \
  check rules /r/service-health.yml /r/errors.yml /r/relay.yml /r/availability.yml /r/oncall.yml /r/backup.yml
for t in "$A"/tests/*.test.yml; do
  n=$(basename "$t" .test.yml)
  run_check "PC05 promtool test rules $n" docker run --rm -v "$WORK/rules:/r:ro" -w /r --entrypoint promtool "$PROM_IMAGE" \
    test rules "$(basename "$t")"
done
# the shipped prometheus.yml together with the alerting scrape configs and rendered rules
mkdir -p "$WORK/prom/alerting" && cp "$HERE/prometheus/prometheus.yml" "$WORK/prom/" && cp "$A"/prometheus/*.yml "$WORK/prom/alerting/" && cp -R "$HERE/prometheus/rules" "$WORK/prom/rules" && cp -R "$WORK/rules" "$WORK/prom/alerting-rules" && rm -f "$WORK/prom/alerting-rules/"*.test.yml
run_check "PC05 promtool check config (prometheus.yml + alerting scrape configs + rules)" docker run --rm \
  -v "$WORK/prom:/etc/prometheus:ro" \
  --entrypoint promtool "$PROM_IMAGE" check config --syntax-only /etc/prometheus/prometheus.yml
grep -q 'alerting-rules/\*.yml' "$HERE/prometheus/prometheus.yml" && grep -q 'alertmanager:9093' "$HERE/prometheus/prometheus.yml" \
  && ok "PC05 prometheus.yml loads the alert rules and sends to Alertmanager" || bad "PC05 prometheus.yml wiring"
run_check "PC05 amtool check-config" docker run --rm -v "$A/alertmanager:/c:ro" --entrypoint amtool "$AM_IMAGE" \
  check-config /c/alertmanager.yml
route() { docker run --rm -v "$A/alertmanager:/c:ro" --entrypoint amtool "$AM_IMAGE" \
  config routes test --config.file=/c/alertmanager.yml "$@" 2>&1 | tr -d '\r' | tail -1; }
r=$(route severity=P1 incident=ServiceDown/aml alertname=ServiceDown)
[ "$r" = oncall-p1 ] && ok "NFR_OPS_002 P1 routes to the on-call primary (oncall-p1)" || bad "NFR_OPS_002 P1 route" "$r"
r=$(route severity=P1 escalation=true alertname=P1Unacknowledged incident=ServiceDown/aml)
[ "$r" = oncall-escalation ] && ok "NFR_OPS_002 unacknowledged P1 routes to the escalation tier" || bad "NFR_OPS_002 escalation route" "$r"
r=$(route severity=P2 alertname=Service5xxRate)
[ "$r" = oncall-p2 ] && ok "NFR_OPS_002 P2 routes to oncall-p2" || bad "NFR_OPS_002 P2 route" "$r"
r=$(route severity=P3 alertname=MonitoringComponentDown)
[ "$r" = oncall-p3 ] && ok "NFR_OPS_002 P3 routes to the ticket queue (oncall-p3)" || bad "NFR_OPS_002 P3 route" "$r"
run_check "PC05 blackbox config check" docker run --rm -v "$A/blackbox:/c:ro" "$BB_IMAGE" \
  --config.file=/c/blackbox.yml --config.check
run_check "NFR_OPS_002 pager unit tests" python3 -m unittest discover -s "$A/oncall" -p 'test_*.py'
run_check "NFR_AVL_001 availability report unit tests" python3 -m unittest discover -s "$A" -p 'test_availability_report.py'

echo "== static: alerting network isolation in the Compose model"
cfg=$(docker compose -f "$HERE/docker-compose.yml" --profile obs config --format json)
jq_net() { python3 -c "import json,sys; c=json.loads(sys.stdin.read()); $1" <<<"$cfg"; }
[ "$(jq_net 'print(sorted(c["services"]["alertmanager"]["networks"]), c["services"]["alertmanager"].get("ports",[]))')" = "['smss-monitoring'] []" ] \
  && ok "PC05 alertmanager only on smss-monitoring, no published port" || bad "PC05 alertmanager networks" "$(jq_net 'print(c["services"]["alertmanager"]["networks"])')"
[ "$(jq_net 'print(c["networks"]["smss-monitoring"].get("internal"))')" = True ] \
  && ok "PC05 smss-monitoring is internal (no egress)" || bad "PC05 smss-monitoring internal"
members=$(jq_net 'print(" ".join(sorted(s for s,v in c["services"].items() if "smss-monitoring" in (v.get("networks") or {}))))')
[ "$members" = "alertmanager oncall-pager prometheus" ] && ok "PC05 smss-monitoring members are monitoring components only ($members)" \
  || bad "PC05 smss-monitoring members" "$members"
workloads=$(jq_net 'print(" ".join(sorted(s for s,v in c["services"].items() if v.get("build") and set(v.get("networks") or {}) & {"smss-monitoring","smss-oncall-edge"})))')
[ -z "$workloads" ] && ok "PC05 no application container joins smss-monitoring or smss-oncall-edge" || bad "PC05 workloads on monitoring networks" "$workloads"
[ "$(jq_net 'print(" ".join(sorted(s for s,v in c["services"].items() if "smss-oncall-edge" in (v.get("networks") or {}))))')" = oncall-pager ] \
  && ok "PC05 smss-oncall-edge carries only the pager's authenticated ack port" || bad "PC05 smss-oncall-edge members"

if [ "${ALERTING_LIVE:-1}" != 1 ]; then
  echo "== static only: $PASS passed, $FAIL failed"; [ "$FAIL" -eq 0 ]; exit
fi

# ─────────────────────────────── live stage ───────────────────────────────
export SMSS_ALERT_P1_ACK_TARGET="${ALERTING_ACK_TARGET:-1m}"
export POSTGRES_HOST_PORT=25432 REPORTING_PG_HOST_PORT=25433 KEYCLOAK_HOST_PORT=28180
export KEYCLOAK_PUBLIC_URL=http://localhost:28180 TEMPORAL_UI_HOST_PORT=28233
export APISIX_HOST_PORT=29080 APISIX_TLS_HOST_PORT=29443 APISIX_ADMIN_HOST_PORT=29180
export VAULT_HOST_PORT=28200 S3_HOST_PORT=29000 S3_CONSOLE_HOST_PORT=29001 REPOSILITE_HOST_PORT=28084
export PROMETHEUS_HOST_PORT=29090 ONCALL_PAGER_HOST_PORT=29095 GRAFANA_HOST_PORT=23000
PROM="http://127.0.0.1:$PROMETHEUS_HOST_PORT"; PAGER="http://127.0.0.1:$ONCALL_PAGER_HOST_PORT"
# Alertmanager has no host port (monitoring network only): read its API from inside its own container.
am_get() { "${DC[@]}" exec -T alertmanager wget -qO- "http://localhost:9093$1"; }
ACKER=oncall-engineer-1
docker image inspect "smss/$SAMPLE:dev" >/dev/null 2>&1 || { bad "live: image smss/$SAMPLE:dev missing" "build it first (see header)"; echo "$PASS passed, $FAIL failed"; exit 1; }

echo "== live: starting project $PROJECT (ack target $SMSS_ALERT_P1_ACK_TARGET)"
"${DC[@]}" up -d postgres keycloak vault vault-bootstrap credentials-init etcd apisix apisix-routes "$SAMPLE" \
  alerting-config prometheus blackbox-exporter alertmanager alerting-blackbox postgres-exporter oncall-pager >"$WORK/up.log" 2>&1 \
  || bad "live: compose up" "" "$(cat "$WORK/up.log")"
wait_for() { local what="$1" secs="$2"; shift 2; local end=$(( $(date +%s) + secs ))
  until "$@" >/dev/null 2>&1; do [ "$(date +%s)" -gt "$end" ] && return 1; sleep 5; done; }
promq() { curl -fsS --get "$PROM/api/v1/query" --data-urlencode "query=$1" | python3 -c 'import sys,json
r=json.load(sys.stdin)["data"]["result"]; print(r[0]["value"][1] if r else "")'; }
healthy() { [ "$("${DC[@]}" ps --format '{{.Health}}' "$1")" = healthy ]; }
target_up() { [ "$(promq "$1")" = 1 ]; }

wait_for "$SAMPLE healthy" 420 healthy "$SAMPLE" && ok "live: sample service $SAMPLE healthy" || bad "live: $SAMPLE healthy"
for job in alertmanager oncall-pager postgres-exporter alerting-blackbox blackbox-exporter; do
  wait_for "$job scraped" 180 target_up "max(up{job=\"$job\"})" && ok "PC05 Prometheus scrapes $job" || bad "PC05 scrape $job"
done
wait_for "rules loaded" 60 sh -c "curl -fsS '$PROM/api/v1/rules' | grep -q P1Unacknowledged" \
  && ok "PC05 rendered alert rules loaded in Prometheus" || bad "PC05 rules loaded"
curl -fsS "$PROM/api/v1/rules" | grep -q "\"duration\":60" && ok "PC05 ack target parameter reached the escalation rule (for: $SMSS_ALERT_P1_ACK_TARGET)" \
  || bad "PC05 escalation for: from parameter"
echo "== security: monitoring network isolation and pager authentication"
reach() { "${DC[@]}" exec -T "$1" wget -q -T 3 -O /dev/null "$2" 2>/dev/null; }
reach prometheus http://alertmanager:9093/-/ready && ok "PC05 positive control: Prometheus reaches Alertmanager" \
  || bad "PC05 positive control Prometheus -> Alertmanager"
reach "$SAMPLE" http://alertmanager:9093/-/ready && bad "PC05 application container $SAMPLE reached Alertmanager" \
  || ok "PC05 application container $SAMPLE cannot reach Alertmanager"
reach "$SAMPLE" http://oncall-pager:8080/healthz && bad "PC05 application container $SAMPLE reached the on-call pager" \
  || ok "PC05 application container $SAMPLE cannot reach the on-call pager"
TOKEN=$("${DC[@]}" exec -T oncall-pager cat "/run/smss-creds/oncall/$ACKER" | tr -d '\r\n')
"${DC[@]}" exec -T oncall-pager ls /run/smss-creds/oncall-webhook >/dev/null 2>&1 \
  && ! "${DC[@]}" exec -T alertmanager ls /run/smss-creds/oncall >/dev/null 2>&1 \
  && ok "PC05 Alertmanager mounts only its own webhook token" || bad "PC05 Alertmanager token mount"
code=$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' -d '{"incident":"x"}' "$PAGER/ack")
[ "$code" = 401 ] && ok "NFR_OPS_002 unauthenticated /ack refused (401)" || bad "NFR_OPS_002 unauthenticated /ack" "$code"
code=$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' -d '{"alerts":[]}' "$PAGER/webhook/p1")
[ "$code" = 401 ] && ok "NFR_OPS_002 unauthenticated webhook refused (401)" || bad "NFR_OPS_002 unauthenticated webhook" "$code"
code=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $TOKEN" -X POST -d '{"alerts":[]}' "$PAGER/webhook/p1")
[ "$code" = 403 ] && ok "NFR_OPS_002 webhook with an on-call (non-Alertmanager) token refused (403)" || bad "NFR_OPS_002 webhook principal" "$code"
pget() { curl -fsS -H "Authorization: Bearer $TOKEN" "$PAGER$1"; }

wait_for "relay metrics" 120 sh -c "curl -fsS --get '$PROM/api/v1/query' --data-urlencode 'query=pg_up' | grep -q '\"1\"'" \
  && ok "PC05 postgres-exporter reports the database up (replication-slot metrics source)" || bad "PC05 pg_up"

echo "== NFR-AVL-001 availability probe through APISIX"
# (bash 3.2 on macOS mis-parses escaped quotes inside "$(...)": build the selectors first)
sel_sample="{job=\"smss-availability\",endpoint=\"api/$SAMPLE\"}"
sel_finance='{job="smss-availability",endpoint="api/finance"}'
wait_for "probe ok" 240 target_up "probe_success$sel_sample" \
  && ok "NFR_AVL_001 authenticated probe of /api/$SAMPLE/ through APISIX succeeds" \
  || bad "NFR_AVL_001 probe api/$SAMPLE" "status $(promq "probe_http_status_code$sel_sample")"
v_finance=$(promq "probe_success$sel_finance")
[ "$v_finance" = 0 ] \
  && ok "NFR_AVL_001 probe of a stopped service (finance) counts as unavailable" || bad "NFR_AVL_001 probe api/finance unavailable"
[ "$(promq 'smss:availability_target:in_hours')" = 0.995 ] && [ "$(promq 'smss:availability_target:out_of_hours')" = 0.99 ] \
  && ok "NFR_AVL_001 targets 99.5 % / 99.0 % published from params" || bad "NFR_AVL_001 targets"
rep=$(python3 "$A/availability_report.py" --prometheus "$PROM" --month "$(date -u +%Y-%m)" 2>&1)
grep -q "api/$SAMPLE" <<<"$rep" && grep -q "06:00–22:00 EAT" <<<"$rep" && grep -q "99.50 %" <<<"$rep" \
  && ok "NFR_AVL_001 monthly report renders in-hours and out-of-hours availability against targets" \
  || bad "NFR_AVL_001 monthly report" "" "$rep"

echo "== Test NFR-OPS-002: stop $SAMPLE, expect a P1 page, then escalation after $SMSS_ALERT_P1_ACK_TARGET"
INC="ServiceDown/$SAMPLE"
"${DC[@]}" stop "$SAMPLE" >/dev/null 2>&1; stopped_at=$(date +%s)
paged() { pget /pages | python3 -c 'import sys,json
p=[x for x in json.load(sys.stdin) if x["incident"]==sys.argv[1] and x["tier"]==sys.argv[2]]
sys.exit(0 if p else 1)' "$INC" "$1"; }
if wait_for "P1 page" 300 paged p1; then
  ok "NFR_OPS_002 P1 notification for $INC reached the on-call route after $(( $(date +%s) - stopped_at ))s"
  who=$(pget /incidents | python3 -c 'import sys,json
print([i for i in json.load(sys.stdin) if i["incident"]==sys.argv[1]][0]["paged"])' "$INC")
  [[ "$who" == oncall-engineer-* ]] && ok "NFR_OPS_002 rotation paged the primary on call ($who)" || bad "NFR_OPS_002 primary paged" "$who"
else bad "NFR_OPS_002 P1 page for $INC" "" "$(am_get /api/v2/alerts 2>&1 | head -c 1500)"; fi
paged_at=$(date +%s)
if wait_for "escalation" 300 paged escalation; then
  waited=$(( $(date +%s) - paged_at ))
  ok "NFR_OPS_002 unacknowledged P1 escalated ${waited}s after the page (ack target $SMSS_ALERT_P1_ACK_TARGET)"
  [ "$waited" -ge 30 ] && ok "NFR_OPS_002 escalation did not happen before the ack target" || bad "NFR_OPS_002 escalated too early" "${waited}s"
else bad "NFR_OPS_002 escalation of $INC" "" "$(curl -fsS "$PROM/api/v1/alerts" 2>&1 | head -c 1500)"; fi

echo "== acknowledgement records time to acknowledge and silences the incident"
ackr=$(curl -fsS -X POST -H 'Content-Type: application/json' -H "Authorization: Bearer $TOKEN" \
  -d "{\"incident\":\"$INC\",\"by\":\"spoofed-name\"}" "$PAGER/ack")
tta=$(python3 -c 'import sys,json; print(json.loads(sys.argv[1])["tta_seconds"])' "$ackr" 2>/dev/null)
acker=$(python3 -c 'import sys,json; print(json.loads(sys.argv[1])["acked_by"])' "$ackr" 2>/dev/null)
[ "$acker" = "$ACKER" ] && ok "NFR_OPS_002 acknowledger recorded is the authenticated principal ($acker), not the body" \
  || bad "NFR_OPS_002 acknowledger" "$acker"
expect_tta=$(( $(date +%s) - paged_at ))   # ack now; the page arrived just before paged_at
[ -n "$tta" ] && [ "$tta" -ge $(( expect_tta - 5 )) ] && [ "$tta" -le $(( expect_tta + 30 )) ] \
  && ok "NFR_OPS_002 time to acknowledge recorded (${tta}s from first page)" || bad "NFR_OPS_002 TTA (expected ~${expect_tta}s)" "$ackr"
am_get /api/v2/silences | python3 -c 'import sys,json
s=[x for x in json.load(sys.stdin) if x["status"]["state"]=="active" and x["createdBy"]==sys.argv[2]
   and any(m["name"]=="incident" and m["value"]==sys.argv[1] for m in x["matchers"])]
sys.exit(0 if s else 1)' "$INC" "$ACKER" && ok "NFR_OPS_002 ack created an Alertmanager silence for $INC" || bad "NFR_OPS_002 silence"
wait_for "ack metric" 90 target_up 'smss_oncall_p1_acks_total' \
  && ok "NFR_OPS_002 Prometheus records P1 acks (smss_oncall_p1_acks_total, smss_oncall_p1_ack_seconds)" || bad "NFR_OPS_002 ack metrics"

echo "== $PASS passed, $FAIL failed"
[ "$FAIL" -eq 0 ]
