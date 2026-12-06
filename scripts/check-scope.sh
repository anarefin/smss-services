#!/usr/bin/env bash
# Scope check: one branch = one service. Run by scripts/finish-service.sh and by agents; not a git hook.
#
#   scripts/check-scope.sh [base]      (base defaults to origin/main, else main)
#
# Branch naming:
#   <service>/<REQ-ID>-name            service branch
#   contracts/<service>/CC-NNN-name    contract branch
# Both kinds may also change the package's own tickets in <pkg-dir>/issues/
# (status updates written by /implement-spec). Contracts live in <pkg-dir>/contracts/.
# Escape hatch for an intentional cross-cutting change: SCOPE_CHECK_SKIP=1
set -euo pipefail

if [ "${SCOPE_CHECK_SKIP:-0}" = "1" ]; then
  echo "check-scope: skipped (SCOPE_CHECK_SKIP=1)"
  exit 0
fi

LEDGER="CONTRACT-CHANGES.md"
CR_FILE="contracts/CHANGE-REQUESTS.md"
INDEX_FILE="contracts/CONTRACTS-INDEX.md"

# Service -> directory map (pkg_dir), shared with the other scripts.
# shellcheck source=lib/packages.sh
. "$(dirname "$0")/lib/packages.sh"

fail() { echo "check-scope: FAIL - $*" >&2; exit 1; }

cd "$(git rev-parse --show-toplevel)"

BASE="${1:-}"
if [ -z "$BASE" ]; then
  if git rev-parse --verify -q origin/main >/dev/null; then BASE="origin/main"; else BASE="main"; fi
fi
git rev-parse --verify -q "$BASE" >/dev/null || fail "base '$BASE' not found"

BRANCH="$(git rev-parse --abbrev-ref HEAD)"
case "$BRANCH" in
  main|master)
    echo "check-scope: on $BRANCH, not a service branch; nothing to check"; exit 0 ;;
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
    "$DIR/contracts/"*)       CONTRACT_TOUCHED=1 ;;
    "$DIR/CONTRACTS.md")      [ "$MODE" = "service" ] && CONTRACT_TOUCHED=1 ;;
    "$DIR/issues/"*)          ;;  # own tickets; .scratch/INDEX.md and other packages stay out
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
  [ "$CONTRACT_TOUCHED" = "0" ] || fail "service branch changes $DIR/contracts/ or $DIR/CONTRACTS.md.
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
      || fail "contract branch changes $DIR/contracts/ but adds no '### CC-NNN' section to $LEDGER"
  fi
fi

echo "check-scope: OK ($MODE branch for $PKG vs $BASE)"
