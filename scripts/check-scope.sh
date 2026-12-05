#!/usr/bin/env bash
# Scope check: one branch = one service. See developer-guide.md §6.
#
#   scripts/check-scope.sh [base]      (base defaults to origin/main, else main)
#
# Branch naming:
#   <service>/<REQ-ID>-name            service branch
#   contracts/<service>/CC-NNN-name    contract branch
# Escape hatch for an intentional cross-cutting change: SCOPE_CHECK_SKIP=1
set -euo pipefail

if [ "${SCOPE_CHECK_SKIP:-0}" = "1" ]; then
  echo "check-scope: skipped (SCOPE_CHECK_SKIP=1)"
  exit 0
fi

LEDGER="CONTRACT-CHANGES.md"
CR_FILE="contracts/CHANGE-REQUESTS.md"
INDEX_FILE="contracts/CONTRACTS-INDEX.md"

# Service -> directory. Keep in sync with the table in the root CLAUDE.md.
pkg_dir() {
  case "$1" in
    platform-compose)     echo "deploy" ;;
    smss-chassis)         echo "libs/smss-chassis" ;;
    smss-loan-math)       echo "libs/smss-loan-math" ;;
    cdc-relay|institution-iam|rule-engine|customer-origination|loan-servicing|\
    collections|finance|compliance-reporting|aml|sector-reports|payment-tracker|\
    integration-hub|provider-sim|notifications|documents|audit|exceptions-recon|\
    migration-service)
                          echo "services/$1" ;;
    web-workspace)        echo "apps/web-workspace" ;;
    dfa-mobile)           echo "apps/dfa-android" ;;
    qa-e2e)               echo "tests/e2e" ;;
    *)                    return 1 ;;
  esac
}

fail() { echo "check-scope: FAIL - $*" >&2; exit 1; }

cd "$(git rev-parse --show-toplevel)"

BASE="${1:-}"
if [ -z "$BASE" ]; then
  if git rev-parse --verify -q origin/main >/dev/null; then BASE="origin/main"; else BASE="main"; fi
fi
git rev-parse --verify -q "$BASE" >/dev/null || fail "base '$BASE' not found"

BRANCH="$(git rev-parse --abbrev-ref HEAD)"
case "$BRANCH" in
  main|master) fail "never commit or push directly to $BRANCH; use a service branch" ;;
  contracts/*/*)
    MODE="contract"; PKG="$(echo "$BRANCH" | cut -d/ -f2)" ;;
  */*)
    MODE="service";  PKG="${BRANCH%%/*}" ;;
  *)
    fail "branch '$BRANCH' does not follow <service>/<REQ-ID>-name or contracts/<service>/CC-NNN-name (rename with: git branch -m <service>/<REQ-ID>-name)" ;;
esac

DIR="$(pkg_dir "$PKG")" || fail "unknown service '$PKG' in branch '$BRANCH'"

CHANGED="$(git diff --name-only "$BASE"...HEAD)"
if [ -z "$CHANGED" ]; then
  echo "check-scope: OK ($MODE branch for $PKG, no changes vs $BASE)"
  exit 0
fi

BAD=""
CONTRACT_TOUCHED=0
LEDGER_TOUCHED=0
while IFS= read -r f; do
  [ -z "$f" ] && continue
  case "$f" in
    "$LEDGER")                LEDGER_TOUCHED=1 ;;
    "contracts/$PKG/"*)       CONTRACT_TOUCHED=1 ;;
    "$DIR/CONTRACTS.md")      [ "$MODE" = "service" ] && CONTRACT_TOUCHED=1 ;;
    "$INDEX_FILE")            [ "$MODE" = "contract" ] || BAD="$BAD $f" ;;
    "$CR_FILE")               [ "$MODE" = "service" ] || BAD="$BAD $f" ;;
    "$DIR/"*)                 [ "$MODE" = "service" ] || BAD="$BAD $f" ;;
    *)                        BAD="$BAD $f" ;;
  esac
done <<< "$CHANGED"

[ -z "$BAD" ] || fail "$MODE branch for '$PKG' touches files outside its scope:$(printf '\n  %s' $BAD)
Raise a row in $CR_FILE or work in that service's own branch."

LEDGER_DIFF=""
if [ "$LEDGER_TOUCHED" = "1" ]; then
  LEDGER_DIFF="$(git diff -U0 "$BASE"...HEAD -- "$LEDGER" | grep -E '^[+-]' | grep -vE '^(\+\+\+|---) ' || true)"
fi

if [ "$MODE" = "service" ]; then
  [ "$CONTRACT_TOUCHED" = "0" ] || fail "service branch changes contracts/$PKG/ or $DIR/CONTRACTS.md.
Contract changes go first in their own branch: contracts/$PKG/CC-NNN-name (developer-guide.md §6)."
  if [ -n "$LEDGER_DIFF" ]; then
    OTHER="$(echo "$LEDGER_DIFF" | grep -vE "^[+-]- \[[ x]\] $PKG: " || true)"
    [ -z "$OTHER" ] || fail "service branch may only change its own '- [ ] $PKG: ...' lines in $LEDGER. Offending lines:
$OTHER"
  fi
else
  [ "$LEDGER_TOUCHED" = "1" ] || fail "contract branch must update $LEDGER"
  if [ "$CONTRACT_TOUCHED" = "1" ]; then
    echo "$LEDGER_DIFF" | grep -qE '^\+### CC-[0-9]{3}' \
      || fail "contract branch changes contracts/$PKG/ but adds no '### CC-NNN' section to $LEDGER"
  fi
fi

echo "check-scope: OK ($MODE branch for $PKG vs $BASE)"
