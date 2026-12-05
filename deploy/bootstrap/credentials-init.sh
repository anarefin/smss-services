#!/bin/sh
# One-shot (platform-compose#02): generates the stack's runtime credentials into the `bootstrap-creds`
# volume on first start, so no credential is ever committed to the repository.
#   clients/<client-id>   Keycloak client-credentials secret per service (+ apisix-gateway, availability-probe)
#   oncall/<principal>    bearer token per on-call pager principal (alerting/oncall/principals.list);
#   oncall-webhook/alertmanager   the webhook principal's token, alone so Alertmanager mounts only it
#   tls/gateway.crt|key   self-signed certificate APISIX terminates TLS with
# Idempotent: existing files are kept, so Keycloak (whose DB keeps the first import) and Vault stay in step.
# Runs in the APISIX image because it already ships openssl (no package download: INT-005).
set -eu
OUT=/creds
SERVICES_FILE=/smss/services.list
mkdir -p "$OUT/clients" "$OUT/tls"

for client in $(grep -v '^#' "$SERVICES_FILE") apisix-gateway availability-probe; do
  f="$OUT/clients/$client"
  if [ ! -s "$f" ]; then
    openssl rand -hex 24 > "$f"
    echo "generated client credential: $client"
  fi
done

# On-call pager bearer tokens (platform-compose#05), one per principal: Alertmanager's webhook + each on-call person.
ONCALL_PRINCIPALS=/smss/oncall-principals.list
if [ -f "$ONCALL_PRINCIPALS" ]; then
  mkdir -p "$OUT/oncall" "$OUT/oncall-webhook"
  for principal in $(grep -v '^#' "$ONCALL_PRINCIPALS"); do
    # Alertmanager's token sits alone in oncall-webhook/ so Alertmanager mounts only its own token
    if [ "$principal" = alertmanager ]; then f="$OUT/oncall-webhook/$principal"; else f="$OUT/oncall/$principal"; fi
    if [ ! -s "$f" ]; then
      openssl rand -hex 24 > "$f"
      echo "generated on-call pager token: $principal"
    fi
  done
fi

if [ ! -s "$OUT/tls/gateway.key" ]; then
  openssl req -x509 -newkey rsa:2048 -nodes -days "${GATEWAY_CERT_DAYS:-825}" \
    -subj "/CN=${GATEWAY_TLS_HOST:-localhost}/O=SMSS dev" \
    -addext "subjectAltName=DNS:${GATEWAY_TLS_HOST:-localhost},DNS:apisix,IP:127.0.0.1" \
    -keyout "$OUT/tls/gateway.key" -out "$OUT/tls/gateway.crt" 2>/dev/null
  echo "generated self-signed gateway certificate for ${GATEWAY_TLS_HOST:-localhost}"
fi

# Readable by the non-root users of the consuming images (keycloak, vault, curl).
chmod -R a+rX "$OUT"
echo "bootstrap credentials ready"
