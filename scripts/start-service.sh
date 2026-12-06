#!/usr/bin/env bash
# Put the main checkout on the right branch for the next run of a service.
#
#   scripts/start-service.sh [service]
#
# - contract ticket #01 open  -> contracts/<service>/CC-NNN-publish-<service>
# - otherwise                 -> <service>/<first REQ-ID of the READY set>-<slug>
# Already on a branch of this service? Keep it (rebased on origin/main if clean).
# Only one service runs per machine, so the branch lives in the main checkout.
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
# shellcheck source=lib/packages.sh
. "$ROOT/scripts/lib/packages.sh"

die() { echo "start-service: $*" >&2; exit 1; }

PKG="${1:-}"
if [ -z "$PKG" ]; then
  REL="$(git rev-parse --show-prefix)"; REL="${REL%/}"
  PKG="$(pkg_from_path "$REL")" || die "run inside a service directory or pass a service name"
fi
pkg_dir "$PKG" >/dev/null || die "unknown service '$PKG'"
cd "$ROOT"

BRANCH="$(git rev-parse --abbrev-ref HEAD)"
DIRTY="$(git status --porcelain --untracked-files=no)"

git fetch -q origin 2>/dev/null || echo "start-service: warning - git fetch failed, using local origin/main"
BASE="origin/main"; git rev-parse --verify -q "$BASE" >/dev/null || BASE="main"

case "$BRANCH" in
  "$PKG"/*|"contracts/$PKG"/*)
    echo "start-service: already on $BRANCH; keeping it."
    if [ -z "$DIRTY" ] && ! git merge-base --is-ancestor "$BASE" HEAD; then
      git rebase -q "$BASE" || die "rebase on $BASE failed; resolve it, then rerun"
      echo "start-service: rebased on $BASE."
    fi
    exit 0 ;;
  main|master) ;;
  *) die "on '$BRANCH', which belongs to another service or run. Finish or park it first: git switch main" ;;
esac

[ -z "$DIRTY" ] || die "uncommitted changes on $BRANCH. Commit or stash them first."
git merge -q --ff-only "$BASE" 2>/dev/null || die "local main has diverged from $BASE; fix main first"

STATUS="$(scripts/service-status.sh "$PKG" --porcelain)"
CONTRACT="$(echo "$STATUS" | awk '$1=="CONTRACT"{print $2}')"
NEXT_CC="$(echo "$STATUS" | awk '$1=="NEXT_CC"{print $2}')"
FIRST="$(echo "$STATUS" | awk '$1=="READY"{print $2; exit}')"
HAS_CC="$(echo "$STATUS" | awk '$1=="CC"{print $2; exit}')"

if [ "$CONTRACT" = "open" ]; then
  NEW="contracts/$PKG/CC-$NEXT_CC-publish-$PKG"
elif [ -n "$FIRST" ]; then
  f="$(ls "$(pkg_dir "$PKG")/issues/$FIRST-"*.md | head -1)"
  slug="$(basename "$f" .md)"; slug="${slug#"$FIRST"-}"; slug="$(echo "$slug" | cut -c1-40 | sed 's/-$//')"
  req="$(grep -m1 '^\*\*Requirements:\*\*' "$f" | grep -oE '[A-Z]+(-[A-Z0-9]+)+-[0-9]{3}' | head -1 || true)"
  NEW="$PKG/${req:-T$FIRST}-$slug"
elif [ -n "$HAS_CC" ]; then
  NEW="$PKG/$HAS_CC-adopt"
else
  scripts/service-status.sh "$PKG"
  die "nothing to build in $PKG right now (no READY tickets, no pending CCs). Pick another service."
fi

if git rev-parse --verify -q "refs/heads/$NEW" >/dev/null; then
  git switch -q "$NEW"
  echo "start-service: switched to existing $NEW"
else
  git switch -q -c "$NEW" "$BASE"
  echo "start-service: created $NEW from $BASE"
fi
