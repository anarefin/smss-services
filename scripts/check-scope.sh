#!/usr/bin/env bash
# Scope check: one branch = one service. Run by scripts/finish-service.sh, by the
# .githooks/pre-push hook and by agents.
#
#   scripts/check-scope.sh [base] [ref] [branch]
#     base   defaults to origin/main, else main
#     ref    commit to check, defaults to HEAD
#     branch name that decides the rules, defaults to the ref's branch (used by the pre-push hook)
#
# Branch naming:
#   <service>/<REQ-ID>-name            service branch
#   contracts/<service>/CC-NNN-name    contract branch
#   root/<topic>                       deliberate cross-cutting change to root/shared files
#                                      (done by hand, never inside an /implement-spec run)
#
# Service branch may change:
#   - <pkg-dir>/** except <pkg-dir>/contracts/ and <pkg-dir>/CONTRACTS.md
#   - its own "- [ ] <service>: ..." lines in CONTRACT-CHANGES.md
#   - contracts/CHANGE-REQUESTS.md: ADD rows whose "Requested by" is this service (no edits)
# Contract branch may change:
#   - <pkg-dir>/contracts/, <pkg-dir>/CONTRACTS.md, <pkg-dir>/issues/
#   - contracts/CONTRACTS-INDEX.md
#   - CONTRACT-CHANGES.md: add its own CC section and summary row; change only summary rows it owns
#   - contracts/CHANGE-REQUESTS.md: only rows whose "Owner" lists this package (Status / MR)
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
trim() { local s="$1"; s="${s#"${s%%[![:space:]]*}"}"; s="${s%"${s##*[![:space:]]}"}"; printf '%s' "$s"; }
# col <diff line> <n>  ->  trimmed n-th cell of a markdown table row ("+| a | b |": n=1 is "a")
col() { local l="${1#[+-]}"; trim "$(printf '%s' "$l" | cut -d'|' -f$(( $2 + 1 )))"; }
# lists_pkg <cell> <pkg>  ->  true if the comma-separated cell names pkg
lists_pkg() { case ",$(printf '%s' "$1" | tr -d ' ')," in *",$2,"*) return 0 ;; esac; return 1; }

cd "$(git rev-parse --show-toplevel)"

BASE="${1:-}"
if [ -z "$BASE" ]; then
  if git rev-parse --verify -q origin/main >/dev/null; then BASE="origin/main"; else BASE="main"; fi
fi
git rev-parse --verify -q "$BASE" >/dev/null || fail "base '$BASE' not found"

REF="${2:-HEAD}"
git rev-parse --verify -q "$REF^{commit}" >/dev/null || fail "ref '$REF' not found"
# 3rd arg: the branch name to judge by (the pre-push hook passes the remote branch name with a sha).
if [ -n "${3:-}" ]; then BRANCH="${3#refs/heads/}"
elif [ "$REF" = "HEAD" ]; then BRANCH="$(git rev-parse --abbrev-ref HEAD)"
else BRANCH="${REF#refs/heads/}"; fi

case "$BRANCH" in
  main|master)
    echo "check-scope: on $BRANCH, not a service branch; nothing to check"; exit 0 ;;
  root/*)
    MODE="root"; PKG="" ;;
  contracts/*/*)
    MODE="contract"; PKG="$(echo "$BRANCH" | cut -d/ -f2)" ;;
  */*)
    MODE="service";  PKG="${BRANCH%%/*}" ;;
  *)
    fail "branch '$BRANCH' does not follow <service>/<REQ-ID>-name, contracts/<service>/CC-NNN-name or root/<topic>
(rename with: git branch -m <service>/<REQ-ID>-name)" ;;
esac

CHANGED="$(git diff --name-only "$BASE"..."$REF")"

if [ "$MODE" = "root" ]; then
  PKGS=""
  while IFS= read -r f; do
    [ -z "$f" ] && continue
    p="$(pkg_from_path "$f")" || continue
    case " $PKGS " in *" $p "*) ;; *) PKGS="$PKGS $p" ;; esac
  done <<< "$CHANGED"
  [ -z "$PKGS" ] || echo "check-scope: WARNING - root branch touches package directories:$PKGS
  Their owners must review this MR."
  echo "check-scope: OK (root branch '$BRANCH' vs $BASE; cross-cutting, reviewed by hand)"
  exit 0
fi

DIR="$(pkg_dir "$PKG")" || fail "unknown service '$PKG' in branch '$BRANCH' (see the root CLAUDE.md table)"

if [ -z "$CHANGED" ]; then
  echo "check-scope: OK ($MODE branch for $PKG, no changes vs $BASE)"
  exit 0
fi

BAD=""
CONTRACT_TOUCHED=0
LEDGER_TOUCHED=0
CR_TOUCHED=0
while IFS= read -r f; do
  [ -z "$f" ] && continue
  case "$f" in
    "$LEDGER")                LEDGER_TOUCHED=1 ;;
    "$CR_FILE")               CR_TOUCHED=1 ;;
    "$DIR/contracts/"*)       CONTRACT_TOUCHED=1 ;;
    "$DIR/CONTRACTS.md")      CONTRACT_TOUCHED=1 ;;
    "$DIR/issues/"*)          ;;  # own tickets; .scratch/INDEX.md and other packages stay out
    "$INDEX_FILE")            [ "$MODE" = "contract" ] || BAD="$BAD $f" ;;
    "$DIR/"*)                 [ "$MODE" = "service" ] || BAD="$BAD $f" ;;
    *)                        BAD="$BAD $f" ;;
  esac
done <<< "$CHANGED"

# shellcheck disable=SC2086
[ -z "$BAD" ] || fail "$MODE branch for '$PKG' touches files outside its scope:$(printf '\n  %s' $BAD)
Raise a row in $CR_FILE, or do the work in that package's own branch."

# Changed lines (+/-) of a root file, without the diff headers.
diff_lines() {
  git diff -U0 "$BASE"..."$REF" -- "$1" | grep -E '^[+-]' | grep -vE '^(\+\+\+|---) ' || true
}

# --- contracts/CHANGE-REQUESTS.md -------------------------------------------------------
if [ "$CR_TOUCHED" = "1" ]; then
  CR_DIFF="$(diff_lines "$CR_FILE")"
  OFFENDING=""
  while IFS= read -r l; do
    [ -z "$l" ] && continue
    case "$l" in
      [+-]\|*) ;;
      *) OFFENDING="$OFFENDING"$'\n'"  $l (not a table row)"; continue ;;
    esac
    if [ "$MODE" = "service" ]; then
      case "$l" in
        -*) OFFENDING="$OFFENDING"$'\n'"  $l (service branches only add rows)" ;;
        +*) lists_pkg "$(col "$l" 3)" "$PKG" \
              || OFFENDING="$OFFENDING"$'\n'"  $l (\"Requested by\" must be $PKG)" ;;
      esac
    else
      lists_pkg "$(col "$l" 4)" "$PKG" \
        || OFFENDING="$OFFENDING"$'\n'"  $l (\"Owner\" must list $PKG)"
    fi
  done <<< "$CR_DIFF"
  [ -z "$OFFENDING" ] || fail "$MODE branch for '$PKG' changes $CR_FILE outside its rights:$OFFENDING"
fi

# --- CONTRACT-CHANGES.md ----------------------------------------------------------------
LEDGER_DIFF=""
[ "$LEDGER_TOUCHED" = "1" ] && LEDGER_DIFF="$(diff_lines "$LEDGER")"

if [ "$MODE" = "service" ]; then
  [ "$CONTRACT_TOUCHED" = "0" ] || fail "service branch changes $DIR/contracts/ or $DIR/CONTRACTS.md.
Contract changes go first in their own branch: contracts/$PKG/CC-NNN-name (developer-guide.md §B)."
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
  # Existing lines may change only if they are this owner's summary rows; added summary rows
  # must be this owner's too. Everything else in the ledger is append-only for a contract branch.
  OFFENDING=""
  while IFS= read -r l; do
    [ -z "$l" ] && continue
    case "$l" in
      [+-]\|\ CC-[0-9]*)
        [ "$(col "$l" 3)" = "$PKG" ] || OFFENDING="$OFFENDING"$'\n'"  $l (summary row of another owner)" ;;
      -*)
        OFFENDING="$OFFENDING"$'\n'"  $l (existing ledger lines are append-only)" ;;
    esac
  done <<< "$LEDGER_DIFF"
  [ -z "$OFFENDING" ] || fail "contract branch for '$PKG' changes $LEDGER outside its rights:$OFFENDING
Consumers change their own lines in their own service branches."
fi

echo "check-scope: OK ($MODE branch for $PKG vs $BASE)"
