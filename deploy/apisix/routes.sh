#!/bin/sh
# One-shot (platform-compose#02): (re)loads APISIX through the Admin API. Idempotent (PUT by id).
#   ssl 1                    gateway certificate from the bootstrap-creds volume (TLS terminates here)
#   route per service        /api/<service>/*  ->  http://<service>:8080 (path unchanged, 18.1 base path)
#   route http-to-https      plain HTTP /api/* -> HTTPS redirect
#     openid-connect         bearer JWT required, verified against Keycloak realm smss (JWKS)
#     smss-rate-limit        per user and per MFI; 429 + Retry-After
# Rate limits are [Default] values, configurable per environment.
set -eu
ADMIN=http://apisix:9180/apisix/admin
KEY="X-API-KEY: $APISIX_ADMIN_KEY"
CREDS=/creds
USER_LIMIT="${RATE_LIMIT_USER_PER_WINDOW:-300}"
MFI_LIMIT="${RATE_LIMIT_MFI_PER_WINDOW:-3000}"
WINDOW="${RATE_LIMIT_WINDOW_SECONDS:-60}"
DISCOVERY="${KEYCLOAK_INTERNAL_URL:-http://keycloak:8080}/realms/smss/.well-known/openid-configuration"

i=0
until curl -fsS -o /dev/null -H "$KEY" "$ADMIN/routes"; do
  i=$((i+1)); [ "$i" -gt 60 ] && { echo "APISIX admin not reachable"; exit 1; }; sleep 2
done

pem() { awk 'BEGIN{ORS="\\n"} {print}' "$1"; }
curl -fsS -o /dev/null -X PUT "$ADMIN/ssls/1" -H "$KEY" -d "{
  \"snis\": [\"${GATEWAY_TLS_HOST:-localhost}\", \"apisix\", \"127.0.0.1\"],
  \"cert\": \"$(pem "$CREDS/tls/gateway.crt")\",
  \"key\": \"$(pem "$CREDS/tls/gateway.key")\"
}"
echo "ssl: gateway certificate loaded"

# plain HTTP on any /api/ path: redirect to HTTPS before any other plugin runs
curl -fsS -o /dev/null -X PUT "$ADMIN/routes/http-to-https" -H "$KEY" -d '{
  "name": "http-to-https",
  "uri": "/api/*",
  "vars": [["scheme", "==", "http"]],
  "plugins": { "redirect": { "http_to_https": true } }
}'
echo "route http /api/* -> https"

GW_SECRET=$(cat "$CREDS/clients/apisix-gateway")
n=0
for svc in $(grep -v '^#' /smss/services.list); do
  n=$((n+1))
  curl -fsS -o /dev/null -X PUT "$ADMIN/routes/$n" -H "$KEY" -d "{
    \"name\": \"$svc\",
    \"uri\": \"/api/$svc/*\",
    \"vars\": [[\"scheme\", \"==\", \"https\"]],
    \"plugins\": {
      \"request-id\": { \"header_name\": \"X-Request-Id\" },
      \"openid-connect\": {
        \"client_id\": \"apisix-gateway\",
        \"client_secret\": \"$GW_SECRET\",
        \"discovery\": \"$DISCOVERY\",
        \"bearer_only\": true,
        \"use_jwks\": true,
        \"realm\": \"smss\"
      },
      \"smss-rate-limit\": { \"user_count\": $USER_LIMIT, \"mfi_count\": $MFI_LIMIT, \"time_window\": $WINDOW }
    },
    \"upstream\": { \"type\": \"roundrobin\", \"nodes\": { \"$svc:8080\": 1 } }
  }"
  echo "route /api/$svc/* -> $svc:8080"
done
