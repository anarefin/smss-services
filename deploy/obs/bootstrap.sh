#!/bin/sh
# One-shot obs-bootstrap (platform-compose#04, NFR-OPS-001). Runs in busybox (musl, static).
#  1. Prometheus targets: one entry per line of bootstrap/services.list -> $SD_DIR/smss-services.json
#     (file_sd; Prometheus re-reads it on change). A service added from deploy/templates/service.compose.yml
#     is already in services.list, so it is scraped for metrics, health and readiness with no extra configuration.
#  2. Health-check tool: copies the static busybox into $TOOLS_DIR for the distroless observability images
#     (collector, Loki, Tempo have no shell or HTTP client).
#   SERVICES_FILE=deploy/bootstrap/services.list SD_DIR=/tmp/sd TOOLS_DIR= sh deploy/obs/bootstrap.sh   # on a host
set -eu
SERVICES_FILE="${SERVICES_FILE:-/smss/services.list}"
SD_DIR="${SD_DIR:-/sd}"
TOOLS_DIR="${TOOLS_DIR-/tools}"
PORT="${SERVICE_PORT:-8080}"

mkdir -p "$SD_DIR"
tmp="$SD_DIR/.smss-services.json.tmp"
{
  printf '['
  sep=''
  for svc in $(grep -v '^#' "$SERVICES_FILE" | tr -d ' \r' | grep -v '^$'); do
    printf '%s\n  {"targets": ["%s:%s"], "labels": {"service": "%s"}}' "$sep" "$svc" "$PORT" "$svc"
    sep=','
  done
  printf '\n]\n'
} > "$tmp"
mv "$tmp" "$SD_DIR/smss-services.json"   # atomic replace: Prometheus never reads a half-written file
echo "prometheus targets: $(grep -c '"targets"' "$SD_DIR/smss-services.json") services"

if [ -n "$TOOLS_DIR" ]; then
  mkdir -p "$TOOLS_DIR"
  cp /bin/busybox "$TOOLS_DIR/busybox"
  chmod 0755 "$TOOLS_DIR/busybox"
  echo "health-check tool: $TOOLS_DIR/busybox"
fi
