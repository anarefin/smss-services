#!/bin/bash
# Keycloak entrypoint (platform-compose#02): exposes the generated client secrets as the
# SMSS_CLIENT_SECRET_<CLIENT> placeholders used by import/smss-realm.json, then starts Keycloak.
# Keycloak imports the realm only when it does not exist yet (its DB keeps the first import).
set -euo pipefail
for f in /run/smss-creds/clients/*; do
  name=$(basename "$f" | tr 'a-z-' 'A-Z_')
  export "SMSS_CLIENT_SECRET_${name}=$(cat "$f")"
done
exec /opt/keycloak/bin/kc.sh start-dev --import-realm "$@"
