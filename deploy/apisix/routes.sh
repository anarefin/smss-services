#!/bin/sh
# Dev routes: http://localhost:9080/<service>/<path>  ->  http://<service>:8080/<path>
# Placeholder until platform-compose adds JWT validation (Keycloak) and rate limits per route.
set -eu
ADMIN=http://apisix:9180/apisix/admin
i=0
until curl -fsS -o /dev/null -H "X-API-KEY: $APISIX_ADMIN_KEY" "$ADMIN/routes"; do
  i=$((i+1)); [ "$i" -gt 30 ] && { echo "APISIX admin not reachable"; exit 1; }; sleep 2
done
put() {
  curl -fsS -o /dev/null -X PUT "$ADMIN/routes/$1" -H "X-API-KEY: $APISIX_ADMIN_KEY" -d "{
    \"uri\": \"/$2/*\",
    \"name\": \"$2\",
    \"plugins\": { \"proxy-rewrite\": { \"regex_uri\": [\"^/$2/(.*)\", \"/\$1\"] } },
    \"upstream\": { \"type\": \"roundrobin\", \"nodes\": { \"$2:8080\": 1 } }
  }"
  echo "route /$2/* -> $2:8080"
}
put 1 aml
put 2 audit
put 3 cdc-relay
put 4 collections
put 5 compliance-reporting
put 6 customer-origination
put 7 documents
put 8 exceptions-recon
put 9 finance
put 10 institution-iam
put 11 integration-hub
put 12 loan-servicing
put 13 migration-service
put 14 notifications
put 15 payment-tracker
put 16 provider-sim
put 17 rule-engine
put 18 sector-reports
