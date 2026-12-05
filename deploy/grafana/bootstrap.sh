#!/bin/sh
# One-shot grafana-bootstrap (platform-compose#04, NFR-OPS-001): per-MFI Grafana organisations. Idempotent.
# For every line "<mfi_id> <code>" of grafana/mfis.list:
#   org         "MFI <code>"
#   datasource  Prometheus (uid prometheus) -> prom-label-proxy, header X-Smss-Mfi-Id: <mfi_id>; the proxy
#               enforces mfi_id="<mfi_id>" on every query and label lookup, so nothing in this organisation can
#               read another MFI's series, whatever the dashboard variable or URL says
#   dashboard   SMSS / MFI business KPIs (dashboards/smss-mfi-kpis.json, the same file org 1 provisions)
#   user        mfi-<code>-viewer, Viewer in that organisation only (removed from the platform org 1)
set -eu
G="${GRAFANA_URL:-http://grafana:3000}"
AUTH="${GRAFANA_ADMIN:-admin}:${GRAFANA_ADMIN_PASSWORD:-admin}"
PROXY="${MFI_PROMETHEUS_URL:-http://prom-label-proxy:8080}"
VIEWER_PASSWORD="${MFI_VIEWER_PASSWORD:?MFI_VIEWER_PASSWORD}"
MFIS="${MFIS_FILE:-/smss/mfis.list}"
DASH="${DASHBOARD_FILE:-/smss/dashboards/smss-mfi-kpis.json}"
TMP=$(mktemp -d)

api() {   # api METHOD PATH ORG [BODY_FILE] -> body on stdout, fails on HTTP >= 400 except 409/412
  _m="$1" _p="$2" _org="$3" _body="${4:-}"
  if [ -n "$_body" ]; then
    _code=$(curl -sS -o "$TMP/out" -w '%{http_code}' -u "$AUTH" -X "$_m" -H 'Content-Type: application/json' \
      -H "X-Grafana-Org-Id: $_org" --data-binary "@$_body" "$G$_p")
  else
    _code=$(curl -sS -o "$TMP/out" -w '%{http_code}' -u "$AUTH" -X "$_m" -H "X-Grafana-Org-Id: $_org" "$G$_p")
  fi
  case "$_code" in 2*|409|412) cat "$TMP/out" ;; *) echo "$_m $_p -> $_code $(cat "$TMP/out")" >&2; return 1 ;; esac
}
num() { sed -n "s/.*\"$1\":\([0-9][0-9]*\).*/\1/p" | head -1; }

remove_from_platform_org() {   # remove_from_platform_org USER_ID LOGIN -> exit 1 unless the user is outside org 1
  _uid="$1" _login="$2"
  _code=$(curl -sS -o "$TMP/del" -w '%{http_code}' -u "$AUTH" -X DELETE "$G/api/orgs/1/users/$_uid") || _code=000
  case "$_code" in
    200|404) ;;
    *) echo "FATAL: removing $_login from the platform org returned HTTP $_code: $(cat "$TMP/del" 2>/dev/null)" >&2; exit 1 ;;
  esac
  _orgs=$(curl -fsS -u "$AUTH" "$G/api/users/$_uid/orgs") \
    || { echo "FATAL: cannot list the organisations of $_login" >&2; exit 1; }
  if printf '%s' "$_orgs" | grep -Eq '"orgId":[[:space:]]*1[,}]'; then
    echo "FATAL: $_login is still a member of the platform org: $_orgs" >&2; exit 1
  fi
}

i=0
until curl -fsS -o /dev/null "$G/api/health"; do
  i=$((i+1)); [ "$i" -gt 60 ] && { echo "Grafana not reachable"; exit 1; }; sleep 2
done

grep -v '^#' "$MFIS" > "$TMP/mfis"     # no pipe: an `exit 1` in the loop must end the script
while read -r mfi code; do
  [ -n "${mfi:-}" ] || continue
  name="MFI $code"
  printf '{"name":"%s"}' "$name" > "$TMP/org.json"
  api POST /api/orgs 1 "$TMP/org.json" >/dev/null
  org=$(api GET "/api/orgs/name/$(printf '%s' "$name" | sed 's/ /%20/g')" 1 | num id)
  { [ -n "$org" ] && [ "$org" != 1 ]; } || { echo "FATAL: organisation '$name' not resolved (got '$org')" >&2; exit 1; }

  printf '{"name":"Prometheus","uid":"prometheus","type":"prometheus","access":"proxy","url":"%s","isDefault":true,
    "jsonData":{"httpHeaderName1":"X-Smss-Mfi-Id","httpMethod":"GET"},"secureJsonData":{"httpHeaderValue1":"%s"}}' \
    "$PROXY" "$mfi" > "$TMP/ds.json"
  if curl -fs -o /dev/null -u "$AUTH" -H "X-Grafana-Org-Id: $org" "$G/api/datasources/uid/prometheus"; then
    api PUT /api/datasources/uid/prometheus "$org" "$TMP/ds.json" >/dev/null
  else
    api POST /api/datasources "$org" "$TMP/ds.json" >/dev/null
  fi

  { printf '{"overwrite":true,"dashboard":'; cat "$DASH"; printf '}'; } > "$TMP/dash.json"
  api POST /api/dashboards/db "$org" "$TMP/dash.json" >/dev/null

  login="mfi-$code-viewer"
  printf '{"name":"%s viewer","login":"%s","password":"%s","OrgId":%s}' "$name" "$login" "$VIEWER_PASSWORD" "$org" > "$TMP/user.json"
  api POST /api/admin/users 1 "$TMP/user.json" >/dev/null
  uid=$(api GET "/api/users/lookup?loginOrEmail=$login" 1 | num id)
  [ -n "$uid" ] || { echo "FATAL: user $login not found" >&2; exit 1; }
  printf '{"loginOrEmail":"%s","role":"Viewer"}' "$login" > "$TMP/member.json"
  api POST "/api/orgs/$org/users" 1 "$TMP/member.json" >/dev/null       # 409 when already a member
  printf '{"role":"Viewer"}' > "$TMP/role.json"
  api PATCH "/api/orgs/$org/users/$uid" 1 "$TMP/role.json" >/dev/null
  # Never a member of the platform organisation (org 1, every MFI's series), whatever auto-assignment did.
  # Fails closed: only 200 (removed) or 404 (not a member) is accepted, then membership is verified.
  remove_from_platform_org "$uid" "$login"
  echo "MFI $code ($mfi): org $org, datasource -> $PROXY, dashboard smss-mfi-kpis, viewer $login"
done < "$TMP/mfis"
rm -rf "$TMP"
