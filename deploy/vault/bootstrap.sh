#!/bin/sh
# One-shot (platform-compose#02): loads Vault with what services need. Vault runs in dev mode
# (in-memory), so this runs on every `docker compose up`; it is idempotent.
#   secret/smss/<service>              per-service credentials (DB role, Keycloak client, object store)
#   secret/smss/shared/field-encryption  where smss-chassis finds its field-encryption keys (FR-SHR-090)
#   transit keys smss-field-encryption (aes256-gcm96, encrypt/decrypt/rewrap/rotate)
#                smss-field-search     (hmac, keyed hashes for exact-match search)
#   policy smss-<service>              read own path + shared config, use the transit keys
#   token  per service, bound to policy smss-<service> only, written to the `vault-tokens` volume as
#          <service>/token; each service mounts only its own <service>/ subpath (VAULT_TOKEN_FILE).
#          The root token stays with vault and this job; no service ever receives it.
# Key material is generated inside Vault and never leaves it; client credentials come from the
# bootstrap-creds volume; each service's object-store key (its own scoped user, objectstore/users.sh) comes
# from the objectstore-creds volume. The object-store admin key is never given to Vault. Nothing here is committed.
set -eu
export VAULT_ADDR="${VAULT_ADDR:-http://vault:8200}"
export VAULT_TOKEN="${VAULT_TOKEN:?VAULT_TOKEN required}"
CREDS=/creds
S3_CREDS=/s3creds
TOKENS=/tokens
TOKEN_PERIOD="${VAULT_SERVICE_TOKEN_PERIOD:-768h}"

i=0
until vault status >/dev/null 2>&1; do
  i=$((i+1)); [ "$i" -gt 60 ] && { echo "vault not reachable"; exit 1; }; sleep 1
done

vault secrets list -format=json | grep -q '"transit/"' || vault secrets enable transit
vault read transit/keys/smss-field-encryption >/dev/null 2>&1 \
  || vault write -f transit/keys/smss-field-encryption type=aes256-gcm96
vault read transit/keys/smss-field-search >/dev/null 2>&1 \
  || vault write -f transit/keys/smss-field-search type=hmac key_size=32

vault kv put secret/smss/shared/field-encryption \
  transit-mount=transit encryption-key=smss-field-encryption search-hash-key=smss-field-search >/dev/null

for svc in $(grep -v '^#' /smss/services.list); do
  schema=$(echo "$svc" | tr '-' '_')
  vault kv put "secret/smss/$svc" \
    db.username="$schema" \
    db.password="$SERVICE_DB_PASSWORD" \
    oauth2.client-id="$svc" \
    oauth2.client-secret="$(cat "$CREDS/clients/$svc")" \
    oauth2.token-uri="$KEYCLOAK_TOKEN_URI" \
    s3.endpoint="$S3_ENDPOINT" \
    s3.access-key="$svc" \
    s3.secret-key="$(cat "$S3_CREDS/$svc")" >/dev/null
  vault policy write "smss-$svc" - >/dev/null <<HCL
path "secret/data/smss/$svc" { capabilities = ["read"] }
path "secret/data/smss/shared/*" { capabilities = ["read"] }
path "transit/encrypt/smss-field-encryption" { capabilities = ["update"] }
path "transit/decrypt/smss-field-encryption" { capabilities = ["update"] }
path "transit/rewrap/smss-field-encryption" { capabilities = ["update"] }
path "transit/hmac/smss-field-search" { capabilities = ["update"] }
HCL
  # Scoped, renewable (periodic) token carrying only smss-<svc>; replaces the token of a previous run.
  dir="$TOKENS/$svc"
  mkdir -p "$dir"
  [ -s "$dir/token" ] && vault token revoke "$(cat "$dir/token")" >/dev/null 2>&1 || true
  vault token create -orphan -policy="smss-$svc" -period="$TOKEN_PERIOD" \
    -display-name="$svc" -field=token > "$dir/token.new"
  mv "$dir/token.new" "$dir/token"
  # world-readable inside its own subpath: the service image's non-root user reads it; no other
  # container mounts this subpath.
  chmod 0555 "$dir"; chmod 0444 "$dir/token"
  echo "vault: secret/smss/$svc + policy smss-$svc + scoped token"
done
echo "vault bootstrap done"
