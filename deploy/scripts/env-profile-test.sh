#!/usr/bin/env bash
# platform-compose#08 – environment profiles (§21.5) with the simulated-time switch (SIM-007) and data rules.
#
# For every environment profile (deploy/profiles/<env>.env) it
#   1. checks the profile file: one SMSS_SIMULATED_TIME_ENABLED line, `true` in Dev, Test and Demo and
#      `false` in UAT and Pre-production (SIM-007); one SMSS_DATA_SEED line naming a synthetic or anonymised
#      seed allowed for that environment (§21.5);
#   2. checks the resolved Compose model: every workload (each `build:` service, provider-sim included)
#      receives the same switch and seed values from the profile; no container mounts anything from outside
#      deploy/ (no production data dump can be mounted) and every database URL points at a Compose database;
#   3. smoke test: runs sample services (provider-sim and one business service) from their images with the
#      profile and reads the switch value inside the container.
#
#   deploy/scripts/env-profile-test.sh                        # every profile, isolated project removed afterwards
#   ENVPROFILE_PROFILES="dev uat" deploy/scripts/env-profile-test.sh
#   ENVPROFILE_SMOKE=0 ...                                    # static checks only (no containers)
#   ENVPROFILE_SAMPLES="provider-sim finance" ...             # sample services (default provider-sim aml)
# Needs docker (Compose v2) and jq; the smoke test needs the sample images (smss/<service>:dev); build one with
#   ./gradlew :services:provider-sim:bootJar && docker compose -f deploy/docker-compose.yml build provider-sim
# Exit code 0 = pass.
set -uo pipefail
HERE=$(cd "$(dirname "$0")/.." && pwd)
COMPOSE_FILE="$HERE/docker-compose.yml"
PROJECT="${ENVPROFILE_PROJECT:-smss-envprofile}"
SAMPLES=(${ENVPROFILE_SAMPLES:-provider-sim aml})
SWITCH=SMSS_SIMULATED_TIME_ENABLED
SEED=SMSS_DATA_SEED

# Expected values, from §21.5 and SIM-007 (independent of the profile files under test).
expected_switch() {
  case "$1" in dev|test|demo) echo true ;; uat|preprod) echo false ;; *) echo "?" ;; esac
}
allowed_seeds() {   # §21.5 "Data" column; production / live data is never allowed in this edition
  case "$1" in
    dev|demo) echo "synthetic" ;;
    test)     echo "synthetic synthetic-anonymised" ;;
    uat)      echo "anonymised-consented" ;;
    preprod)  echo "synthetic-production-sized" ;;
    *)        echo "" ;;
  esac
}
COMPOSE_DATABASES="postgres reporting-postgres"

if [ -n "${ENVPROFILE_PROFILES:-}" ]; then read -r -a PROFILES <<<"$ENVPROFILE_PROFILES"
else PROFILES=(); for f in "$HERE"/profiles/*.env; do PROFILES+=("$(basename "$f" .env)"); done; fi

PASS=0; FAIL=0
ok()  { echo "PASS $1"; PASS=$((PASS+1)); }
bad() { echo "FAIL $1${2:+ — $2}"; FAIL=$((FAIL+1)); }
cleanup() { docker compose -p "$PROJECT" -f "$COMPOSE_FILE" down -v --remove-orphans >/dev/null 2>&1; }
trap cleanup EXIT

dc() { local profile="$1"; shift
       env -u "$SWITCH" -u "$SEED" -u SMSS_ENVIRONMENT -u SPRING_PROFILES_ACTIVE \
         docker compose -p "$PROJECT" --env-file "$HERE/profiles/$profile.env" -f "$COMPOSE_FILE" "$@"; }
profile_value() { grep -E "^$2=" "$HERE/profiles/$1.env" | cut -d= -f2- ; }

for p in "${PROFILES[@]}"; do
  echo "== profile $p"
  want=$(expected_switch "$p")
  [ "$want" != "?" ] && ok "PC08 [$p] is a §21.5 environment" || bad "PC08 [$p] is a §21.5 environment" "unknown profile"

  # ── 1. the profile file ──────────────────────────────────────────────────────────────────────────
  n=$(grep -cE "^$SWITCH=" "$HERE/profiles/$p.env")
  [ "$n" = 1 ] && ok "SIM_007 [$p] profile sets $SWITCH once" || bad "SIM_007 [$p] profile sets $SWITCH once" "found $n"
  got=$(profile_value "$p" "$SWITCH")
  [ "$got" = "$want" ] && ok "SIM_007 [$p] simulated time enabled=$want" \
    || bad "SIM_007 [$p] simulated time enabled=$want" "profile has '$got'"
  seed=$(profile_value "$p" "$SEED")
  n=$(grep -cE "^$SEED=" "$HERE/profiles/$p.env")
  if [ "$n" = 1 ] && grep -qw -- "$seed" <<<"$(allowed_seeds "$p")"; then
    ok "PC08_DATA [$p] seed '$seed' is synthetic or anonymised and allowed here"
  else bad "PC08_DATA [$p] seed allowed for $p" "seed='$seed' lines=$n allowed='$(allowed_seeds "$p")'"; fi

  # ── 2. the resolved Compose model ────────────────────────────────────────────────────────────────
  if ! cfg=$(dc "$p" config --format json 2>&1); then bad "PC08 [$p] compose config resolves" "$cfg"; continue; fi
  workloads=$(jq -r '.services|to_entries[]|select(.value.build!=null and .value.labels["com.smss.role"]!="infrastructure")|.key' <<<"$cfg")
  grep -qx provider-sim <<<"$workloads" && ok "SIM_007 [$p] provider-sim is a workload under test" \
    || bad "SIM_007 [$p] provider-sim is a workload under test"
  wrong=$(jq -r --arg k "$SWITCH" --arg v "$want" '.services|to_entries[]|select(.value.build!=null and .value.labels["com.smss.role"]!="infrastructure")
          |select((.value.environment[$k]//"<unset>")!=$v)|"\(.key)=\(.value.environment[$k]//"<unset>")"' <<<"$cfg")
  [ -z "$wrong" ] && ok "SIM_007 [$p] all $(wc -w <<<"$workloads" | tr -d ' ') workloads read $SWITCH=$want" \
    || bad "SIM_007 [$p] every workload reads $SWITCH=$want" "$(tr '\n' ' ' <<<"$wrong")"
  wrong=$(jq -r --arg k "$SEED" --arg v "$seed" '.services|to_entries[]|select(.value.build!=null and .value.labels["com.smss.role"]!="infrastructure")
          |select((.value.environment[$k]//"<unset>")!=$v)|.key' <<<"$cfg")
  [ -z "$wrong" ] && ok "PC08_DATA [$p] every workload reads $SEED=$seed" \
    || bad "PC08_DATA [$p] every workload reads $SEED=$seed" "$(tr '\n' ' ' <<<"$wrong")"
  outside=$(jq -r --arg d "$HERE/" '.services|to_entries[]|.key as $k|(.value.volumes//[])[]
            |select(.type=="bind")|select((.source+"/")|startswith($d)|not)|"\($k):\(.source)"' <<<"$cfg")
  [ -z "$outside" ] && ok "PC08_DATA [$p] no container mounts data from outside deploy/ (no production data)" \
    || bad "PC08_DATA [$p] no container mounts data from outside deploy/" "$(tr '\n' ' ' <<<"$outside")"
  foreign=$(jq -r '.services|to_entries[]|.key as $k|(.value.environment//{})|to_entries[]
            |select(.key|test("(DB|JDBC|DATASOURCE)_?URL$"))|"\($k) \(.value)"' <<<"$cfg" |
            while read -r s url; do host=$(sed -E 's#^[a-z:]*//([^:/]+).*#\1#' <<<"$url")
              grep -qw -- "$host" <<<"$COMPOSE_DATABASES" || echo "$s:$host"; done)
  [ -z "$foreign" ] && ok "PC08_DATA [$p] every database URL points at a Compose database" \
    || bad "PC08_DATA [$p] every database URL points at a Compose database" "$(tr '\n' ' ' <<<"$foreign")"

  # ── 3. smoke test: the switch value seen inside sample service containers ────────────────────────
  [ "${ENVPROFILE_SMOKE:-1}" = 1 ] || continue
  for s in "${SAMPLES[@]}"; do
    img=$(jq -r --arg s "$s" '.services[$s].image//empty' <<<"$cfg")
    if [ -z "$img" ] || ! docker image inspect "$img" >/dev/null 2>&1; then
      bad "SIM_007_SMOKE [$p] $s sees $SWITCH=$want" "image '$img' not built (see header)"; continue
    fi
    # --no-deps skips vault-bootstrap, which creates each service's subpath of the vault-tokens volume; a missing
    # subpath stops the container from starting. Create the subpaths (empty) in this throwaway project's volumes.
    jq -r --arg s "$s" '.services[$s].volumes[]? | select(.type=="volume" and .volume.subpath) | "\(.source) \(.volume.subpath)"' <<<"$cfg" |
      while read -r src sub; do
        vol="${PROJECT}_$src"
        docker volume inspect "$vol" >/dev/null 2>&1 || docker volume create \
          --label "com.docker.compose.project=$PROJECT" --label "com.docker.compose.volume=$src" "$vol" >/dev/null
        docker run --rm --pull never --user 0 --entrypoint mkdir -v "$vol:/v" "$img" -p "/v/$sub" >/dev/null 2>&1
      done
    seen=$(dc "$p" run --rm --no-deps --pull never --entrypoint printenv "$s" "$SWITCH" 2>/dev/null | tr -d '\r')
    [ "$seen" = "$want" ] && ok "SIM_007_SMOKE [$p] $s sees $SWITCH=$want" \
      || bad "SIM_007_SMOKE [$p] $s sees $SWITCH=$want" "container saw '$seen'"
  done
  cleanup
done

echo "== $PASS passed, $FAIL failed"
[ "$FAIL" = 0 ]
