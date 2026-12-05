#!/bin/sh
# Prints the Compose entry for a backend service from deploy/templates/service.compose.yml.
#   deploy/scripts/new-service-entry.sh loan-servicing >> /tmp/entry.yml
set -eu
svc="${1:?usage: new-service-entry.sh <service-dir-name>}"
schema=$(echo "$svc" | tr '-' '_')
here=$(cd "$(dirname "$0")/.." && pwd)
sed -n '/^  __SERVICE__:/,$p' "$here/templates/service.compose.yml" \
  | sed -e "s/__SERVICE__/$svc/g" -e "s/__SCHEMA__/$schema/g"
