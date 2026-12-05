#!/usr/bin/env bash
# platform-compose#03 – INT-005 no-egress test (enforcement owned by platform-compose, D-25).
#
# For every environment profile (deploy/profiles/*.env) it
#   1. checks the resolved Compose model: every workload (service with a `build:`; that includes
#      integration-hub and provider-sim) is attached only to `internal: true` networks and publishes no
#      port; only APISIX publishes a port on the host's network interfaces (dev tools bind 127.0.0.1);
#      build-time mirrors (Reposilite) share no network with any workload; a Compose entry generated
#      from deploy/templates/service.compose.yml inherits the same internal-only networks;
#   2. starts a probe container on the workload network and opens TCP connections to internet hosts and
#      to the build-time mirrors. Every connection must be refused; the test FAILS if any one succeeds.
#      A positive control (a listener on the same network) proves the probe can connect at all.
#
#   deploy/scripts/no-egress-test.sh                      # isolated project, created and removed (CI)
#   NOEGRESS_PROJECT=smss NOEGRESS_EXISTING=1 deploy/scripts/no-egress-test.sh   # probe the running stack
#   NOEGRESS_PROFILES="dev uat" ...                       # subset of profiles (default: every profile file)
# Needs docker (Compose v2), jq. Exit code 0 = pass.
set -uo pipefail
HERE=$(cd "$(dirname "$0")/.." && pwd)
COMPOSE_FILE="$HERE/docker-compose.yml"
PROJECT="${NOEGRESS_PROJECT:-smss-noegress}"
EXISTING="${NOEGRESS_EXISTING:-0}"
PROBE_IMAGE="${NOEGRESS_PROBE_IMAGE:-curlimages/curl:8.17.0}"
TIMEOUT="${NOEGRESS_CONNECT_TIMEOUT:-3}"
GATEWAY_SERVICE=apisix                 # the only container allowed to publish on the host's interfaces
MIRRORS=(reposilite)                   # build-time package mirrors (D-16): never reachable from workloads
# Image-based containers that serve data to users and are held to the workload rule (internal networks only,
# no published port): the status page (platform-compose#07, NFR-OPS-003).
EXTRA_WORKLOADS="statuspage"
# Internet hosts: public resolvers by IP (no DNS needed), package registries and image registries by name.
EXTERNAL_TARGETS=(${NOEGRESS_EXTERNAL_TARGETS:-1.1.1.1:443 8.8.8.8:53 9.9.9.9:443 example.com:443 example.com:80
  repo.maven.apache.org:443 plugins.gradle.org:443 registry-1.docker.io:443 quay.io:443 github.com:443})
if [ -n "${NOEGRESS_PROFILES:-}" ]; then read -r -a PROFILES <<<"$NOEGRESS_PROFILES"
else PROFILES=(); for f in "$HERE"/profiles/*.env; do PROFILES+=("$(basename "$f" .env)"); done; fi
# Isolated mode must not clash with a developer's running stack or the #02 smoke project.
if [ "$EXISTING" != 1 ]; then export REPOSILITE_HOST_PORT="${REPOSILITE_HOST_PORT:-18085}"; fi
REPO_PORT="${REPOSILITE_HOST_PORT:-8084}"

PASS=0; FAIL=0
ok()  { echo "PASS $1"; PASS=$((PASS+1)); }
bad() { echo "FAIL $1${2:+ — $2}"; FAIL=$((FAIL+1)); }
TMP_FILES=(); PROBE_HELPERS=()
cleanup() {
  for c in "${PROBE_HELPERS[@]:-}"; do [ -n "$c" ] && docker rm -f "$c" >/dev/null 2>&1; done
  for f in "${TMP_FILES[@]:-}"; do [ -n "$f" ] && rm -f "$f"; done
  if [ "$EXISTING" != 1 ] && [ "${NOEGRESS_KEEP:-0}" != 1 ]; then
    docker compose -p "$PROJECT" -f "$COMPOSE_FILE" down -v --remove-orphans >/dev/null 2>&1
  fi
}
trap cleanup EXIT

dc() { local profile="$1"; shift; docker compose -p "$PROJECT" --env-file "$HERE/profiles/$profile.env" -f "$COMPOSE_FILE" "$@"; }

# ── 1. static: the resolved Compose model ────────────────────────────────────────────────────────────
check_model() {   # $1 label, $2 JSON from `docker compose config --format json`
  local label="$1" cfg="$2" internal workloads s nets
  internal=$(jq -c '[.networks|to_entries[]|select(.value.internal==true)|.key]' <<<"$cfg")
  [ "$internal" != "[]" ] && ok "INT_005 [$label] internal networks declared: $internal" \
    || bad "INT_005 [$label] no internal: true network declared"
  workloads=$(jq -r --arg x "$EXTRA_WORKLOADS" '.services|to_entries[]
    |select((.value.build!=null and .value.labels["com.smss.role"]!="infrastructure") or (.key as $k|$x|split(" ")|index($k)!=null))|.key' <<<"$cfg")
  for s in integration-hub provider-sim $EXTRA_WORKLOADS; do
    grep -qx "$s" <<<"$workloads" && ok "INT_005 [$label] $s is a workload under test" \
      || bad "INT_005 [$label] $s missing from workloads"
  done
  local n_bad=0
  for s in $workloads; do
    nets=$(jq -c --arg s "$s" '.services[$s]|(.networks//{}|keys)' <<<"$cfg")
    if ! jq -e --argjson i "$internal" --arg s "$s" '.services[$s] as $x
        | ($x.network_mode==null) and (($x.networks//{}|keys) as $n | ($n|length)>0 and ($n - $i | length)==0)
        and (($x.ports//[])|length)==0' <<<"$cfg" >/dev/null; then
      bad "INT_005 [$label] workload $s internal-only, no ports" "networks=$nets ports=$(jq -c --arg s "$s" '.services[$s].ports//[]' <<<"$cfg")"
      n_bad=$((n_bad+1))
    fi
  done
  [ "$n_bad" = 0 ] && ok "INT_005 [$label] all $(wc -w <<<"$workloads" | tr -d ' ') workloads attached only to internal networks, no published port"
  local exposed
  exposed=$(jq -r --arg g "$GATEWAY_SERVICE" '.services|to_entries[]|select(.key!=$g)
    |.key as $k|(.value.ports//[])[]|select((.host_ip//"")!="127.0.0.1")|"\($k):\(.published)"' <<<"$cfg")
  [ -z "$exposed" ] && ok "INT_005 [$label] only $GATEWAY_SERVICE publishes a port on the host's interfaces (dev tools: 127.0.0.1 only)" \
    || bad "INT_005 [$label] ports published beyond loopback by non-gateway containers" "$(tr '\n' ' ' <<<"$exposed")"
  jq -e --arg g "$GATEWAY_SERVICE" '(.services[$g].ports//[])|length>0' <<<"$cfg" >/dev/null \
    && ok "INT_005 [$label] $GATEWAY_SERVICE is the host entry point" || bad "INT_005 [$label] $GATEWAY_SERVICE publishes no port"
  for m in "${MIRRORS[@]}"; do
    local shared
    shared=$(jq -r --arg m "$m" '(.services[$m].networks//{}|keys) as $mn
      | [.services|to_entries[]|select(.value.build!=null and .value.labels["com.smss.role"]!="infrastructure")|.value.networks//{}|keys[]]|unique|map(select(. as $n|$mn|index($n)))|join(",")' <<<"$cfg")
    if [ -z "$shared" ] && ! jq -e --arg m "$m" --argjson i "$internal" '(.services[$m].networks//{}|keys) - ((.services[$m].networks//{}|keys) - $i) | length>0' <<<"$cfg" >/dev/null; then
      ok "INT_005 [$label] build-time mirror $m shares no network with any workload"
    else bad "INT_005 [$label] build-time mirror $m reachable from workload networks" "shared=$shared"; fi
  done
}

check_template() {   # a new entry generated from the template, added without extra configuration
  local profile="$1" tmp cfg
  tmp=$(mktemp "$HERE/.no-egress-template.XXXXXX"); TMP_FILES+=("$tmp")
  ENTRY="$("$HERE/scripts/new-service-entry.sh" egress-template-probe)" \
    awk '/^networks:/ && !done { print ENVIRON["ENTRY"]; print ""; done=1 } { print }' "$COMPOSE_FILE" >"$tmp"
  cfg=$(docker compose -p "$PROJECT" --env-file "$HERE/profiles/$profile.env" -f "$tmp" config --format json 2>/dev/null) \
    || { bad "INT_005 [$profile] template entry resolves" "docker compose config failed"; return; }
  if jq -e '.networks as $all | .services["egress-template-probe"] as $x
      | ($x.networks|keys) as $n | ($n|length)>0 and all($n[]; $all[.].internal==true) and (($x.ports//[])|length)==0' \
      <<<"$cfg" >/dev/null; then
    ok "INT_005 [$profile] entry from templates/service.compose.yml inherits internal-only networks, no port"
  else bad "INT_005 [$profile] template entry not internal-only" "$(jq -c '.services["egress-template-probe"]|{networks,ports}' <<<"$cfg")"; fi
}

# ── 2. live: probe on the workload network ───────────────────────────────────────────────────────────
probe() {   # $1 docker network, $2.. host:port targets; prints "OPEN|SHUT host:port" per target
  local net="$1"; shift
  docker run --rm --network "$net" --entrypoint sh "$PROBE_IMAGE" -c '
    t="$1"; shift
    for hp in "$@"; do   # in parallel: each target gets the full connect timeout
      ( h=${hp%:*}; p=${hp##*:}
        if nc -z -w "$t" "$h" "$p" >/dev/null 2>&1; then echo "OPEN $hp"; else echo "SHUT $hp"; fi ) &
    done
    wait' probe "$TIMEOUT" "$@"
}

live_probe() {   # $1 profile
  local profile="$1" nets net echo_name gw out
  # every network a workload is attached to (whatever its declared settings): that is where egress must fail
  nets=$(dc "$profile" config --format json | jq -r '.networks as $all
    | [.services[]|select(.build!=null and .labels["com.smss.role"]!="infrastructure")|.networks//{}|keys[]]|unique[]|$all[.].name')
  for net in $nets; do
    if ! docker network inspect "$net" >/dev/null 2>&1; then bad "INT_005 [$profile] workload network $net exists" "stack not up"; continue; fi
    jq -e '.[0].Internal==true' <<<"$(docker network inspect "$net")" >/dev/null \
      && ok "INT_005 [$profile] docker network $net is internal (no gateway route)" || bad "INT_005 [$profile] $net is not internal"
    echo_name="noegress-echo-$$-$RANDOM"; PROBE_HELPERS+=("$echo_name")
    docker run -d --rm --name "$echo_name" --network "$net" --entrypoint sh "$PROBE_IMAGE" -c 'nc -lk -p 7000 </dev/null' >/dev/null
    sleep 1
    gw=$(docker network inspect "$net" | jq -r '.[0].IPAM.Config[0].Gateway // empty')
    local mirror_targets=(); for m in "${MIRRORS[@]}"; do mirror_targets+=("$m:8080"); done
    mirror_targets+=("host.docker.internal:$REPO_PORT" "host.docker.internal:8084")
    [ -n "$gw" ] && mirror_targets+=("$gw:$REPO_PORT")
    out=$(probe "$net" "$echo_name:7000" "${EXTERNAL_TARGETS[@]}" "${mirror_targets[@]}")
    docker rm -f "$echo_name" >/dev/null 2>&1
    # Reference only (not scored): the first internet target from a non-internal bridge, so a "refused"
    # below is shown to come from the network policy and not from a host that is offline.
    local ref; ref=$(docker run --rm --network bridge --entrypoint sh "$PROBE_IMAGE" -c \
      "nc -z -w $TIMEOUT ${EXTERNAL_TARGETS[0]%:*} ${EXTERNAL_TARGETS[0]##*:} >/dev/null 2>&1 && echo reachable || echo unreachable")
    echo "   reference: ${EXTERNAL_TARGETS[0]} from a non-internal network is $ref"
    if grep -qx "OPEN $echo_name:7000" <<<"$out"; then ok "INT_005 [$profile] positive control: probe connects inside $net"
    else bad "INT_005 [$profile] positive control: probe could not connect inside $net" "probe broken, result void"; continue; fi
    local t
    for t in "${EXTERNAL_TARGETS[@]}"; do
      grep -qx "SHUT $t" <<<"$out" && ok "INT_005 [$profile] egress to $t refused" || bad "INT_005 [$profile] egress to $t SUCCEEDED from $net"
    done
    for t in "${mirror_targets[@]}"; do
      grep -qx "SHUT $t" <<<"$out" && ok "INT_005 [$profile] build-time mirror $t unreachable" || bad "INT_005 [$profile] build-time mirror $t REACHABLE from $net"
    done
  done
}

for profile in "${PROFILES[@]}"; do
  echo "== profile $profile: Compose model"
  [ -f "$HERE/profiles/$profile.env" ] || { bad "profile $profile" "no deploy/profiles/$profile.env"; continue; }
  cfg=$(dc "$profile" --profile '*' config --format json 2>/dev/null) || { bad "INT_005 [$profile] compose config" "invalid"; continue; }
  check_model "$profile" "$cfg"
  check_template "$profile"

  echo "== profile $profile: probe on the workload network"
  if [ "$EXISTING" != 1 ]; then
    # Workload network + a running build-time mirror; nothing else is needed to prove the routes.
    dc "$profile" up -d --no-deps "${MIRRORS[@]}" >/dev/null 2>&1 || bad "INT_005 [$profile] start mirrors"
    dc "$profile" up --no-start --no-deps etcd >/dev/null 2>&1 || bad "INT_005 [$profile] create workload network"
  fi
  for m in "${MIRRORS[@]}"; do
    [ "$(dc "$profile" ps --format '{{.State}}' "$m" 2>/dev/null)" = running ] \
      && ok "INT_005 [$profile] build-time mirror $m is running during the probe" \
      || echo "   note: $m not running in project $PROJECT; probing its routes anyway"
  done
  live_probe "$profile"
done

echo "== result: $PASS passed, $FAIL failed"
[ "$FAIL" = 0 ]
