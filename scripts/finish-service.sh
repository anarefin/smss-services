#!/usr/bin/env bash
# Post-run checks for the current service branch, then print an MR description.
#
#   scripts/finish-service.sh [--skip-build]
#
# 1. full Gradle build of the service (service branches only, if it is a Gradle module)
# 2. scripts/check-scope.sh
# 3. every ticket file touched on this branch says "**Status:** done"
# 4. no leftover subagent worktrees
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
# shellcheck source=lib/packages.sh
. "$ROOT/scripts/lib/packages.sh"
cd "$ROOT"

SKIP_BUILD=0; [ "${1:-}" = "--skip-build" ] && SKIP_BUILD=1
BASE="origin/main"; git rev-parse --verify -q "$BASE" >/dev/null || BASE="main"
BRANCH="$(git rev-parse --abbrev-ref HEAD)"
case "$BRANCH" in
  contracts/*/*) MODE="contract"; PKG="$(echo "$BRANCH" | cut -d/ -f2)" ;;
  main|master)   echo "finish-service: on $BRANCH; nothing to finish" >&2; exit 1 ;;
  root/*)        echo "finish-service: $BRANCH is a cross-cutting root branch, not a service run." >&2
                 echo "                Run scripts/check-scope.sh and the affected builds by hand." >&2; exit 1 ;;
  */*)           MODE="service";  PKG="${BRANCH%%/*}" ;;
  *)             echo "finish-service: unexpected branch '$BRANCH'" >&2; exit 1 ;;
esac
DIR="$(pkg_dir "$PKG")"
FAIL=0
step() { printf '\n== %s ==\n' "$*"; }

[ -z "$(git status --porcelain --untracked-files=no)" ] || { echo "finish-service: commit your changes first" >&2; exit 1; }

step "1. Build"
GP="$(gradle_path "$PKG")"
if [ "$MODE" = "contract" ] || [ "$SKIP_BUILD" = 1 ]; then
  echo "skipped ($MODE branch, skip-build=$SKIP_BUILD)"
elif grep -q "\"${GP#:}\"\|\"$GP\"\|:${DIR//\//:}\|\"${PKG}\"" settings.gradle.kts 2>/dev/null && [ "$PKG" != "platform-compose" ]; then
  ./gradlew -q "$GP:build" || FAIL=1
else
  echo "skipped ($DIR is not a Gradle module; run its own build)"
fi

step "2. Scope check"
scripts/check-scope.sh "$BASE" || FAIL=1

step "3. Tickets"
TICKETS="$(git diff --name-only "$BASE"...HEAD -- "$DIR/issues/" || true)"
CLOSED=""
if [ -z "$TICKETS" ]; then
  echo "no ticket files changed on this branch"
else
  while IFS= read -r f; do
    [ -f "$f" ] || continue
    if grep -qE '^\*\*Status:\*\* *done' "$f"; then
      echo "  done      $f"; CLOSED="$CLOSED$f"$'\n'
      if grep -qE '^- \[ \]' "$f"; then echo "            WARNING: unticked acceptance boxes remain"; FAIL=1; fi
    else
      echo "  NOT DONE  $f"; FAIL=1
    fi
  done <<< "$TICKETS"
fi

step "4. Worktrees"
git worktree prune
LEFT="$(git worktree list --porcelain | awk '/^worktree /{print $2}' | grep -F "/.claude/worktrees/" || true)"
if [ -n "$LEFT" ]; then echo "leftover subagent worktrees (remove with: git worktree remove <path>):"; echo "$LEFT" | sed 's/^/  /'; FAIL=1
else echo "none left"; fi

step "MR description (paste into GitLab)"
echo "## $BRANCH"
echo
echo "**Tickets closed**"
if [ -z "$CLOSED" ]; then echo "- none"; else
  printf '%s' "$CLOSED" | while IFS= read -r f; do
    echo "- $PKG#$(basename "$f" | cut -d- -f1): $(head -1 "$f" | sed 's/^# [0-9]*: //') ($(grep -m1 '^\*\*Requirements:\*\*' "$f" | sed 's/^\*\*Requirements:\*\* *//'))"
  done
fi
echo
echo "**Contract changes adopted**"
ADOPTED="$(git log --format=%s "$BASE"..HEAD | grep -oE '^CC-[0-9]{3}' | sort -u | tr '\n' ' ' || true)"
echo "- ${ADOPTED:-none}"
echo
echo "**Change requests raised**"
CRS="$(git diff -U0 "$BASE"...HEAD -- contracts/CHANGE-REQUESTS.md | grep -E '^\+\|' || true)"
if [ -z "$CRS" ]; then echo "- none"; else echo "$CRS" | sed 's/^+/- /'; fi
echo
echo "**Commits**"
git log --format='- %s' "$BASE"..HEAD

echo
if [ "$FAIL" = 0 ]; then echo "finish-service: OK. Next: git push -u origin HEAD, open the MR, review, merge."
else echo "finish-service: FAILED checks above. Fix them before pushing." >&2; exit 1; fi
