#!/bin/sh
# Renders the alert rule templates (rules/*.yml, placeholders @SMSS_...@) with the parameters of params.env;
# a variable already set in the environment wins over the file. POSIX sh + sed, so it runs in the curl image
# (the `alerting-config` one-shot) and on a developer host alike.
#   render.sh <out-dir> [params-file]
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
OUT="${1:?usage: render.sh <out-dir> [params-file]}"
PARAMS="${2:-$HERE/params.env}"
mkdir -p "$OUT"
script=""
for name in $(grep -E '^SMSS_[A-Z0-9_]+=' "$PARAMS" | cut -d= -f1); do
  eval "is_set=\${$name+x}"
  if [ -n "$is_set" ]; then eval "value=\$$name"
  else value=$(grep -E "^$name=" "$PARAMS" | tail -1 | cut -d= -f2-); fi
  case "$value" in *'|'*|*'&'*|*'\'*|*' '*) echo "render.sh: illegal character in $name" >&2; exit 1 ;; esac
  [ -n "$value" ] || { echo "render.sh: $name is empty" >&2; exit 1; }
  script="$script -e s|@$name@|$value|g"
done
for f in "$HERE"/rules/*.yml; do
  # shellcheck disable=SC2086
  sed $script "$f" > "$OUT/$(basename "$f")"
done
if grep -n '@SMSS_[A-Z0-9_]*@' "$OUT"/*.yml >&2; then echo "render.sh: unresolved placeholder" >&2; exit 1; fi
echo "rendered $(ls "$OUT"/*.yml | wc -l | tr -d ' ') rule files into $OUT"

# Probe targets (file_sd) from the service list, so a service added to bootstrap/services.list is probed for
# readiness (inside the network) and for availability through its APISIX route without further configuration.
SERVICES="${SERVICES_LIST:-$HERE/../bootstrap/services.list}"
if [ -f "$SERVICES" ]; then
  mkdir -p "$OUT/targets"
  : > "$OUT/targets/readiness.yml"
  : > "$OUT/targets/availability-api.yml"
  for svc in $(grep -v '^#' "$SERVICES"); do
    printf -- "- targets: ['http://%s:8080/actuator/health/readiness']\n  labels: {service: %s, probe: readiness}\n" \
      "$svc" "$svc" >> "$OUT/targets/readiness.yml"
    printf -- "- targets: ['https://apisix:9443/api/%s/v1/']\n  labels: {entrypoint: api, endpoint: api/%s, service: %s}\n" \
      "$svc" "$svc" "$svc" >> "$OUT/targets/availability-api.yml"
  done
  echo "generated probe targets for $(grep -cv '^#' "$SERVICES") services into $OUT/targets"
fi
chmod -R a+rX "$OUT"
