#!/usr/bin/env bash
# Put a checkout on the right branch for the next run of a service.
#
#   scripts/start-service.sh [service]              branch in this checkout (one service at a time)
#   scripts/start-service.sh <service> --worktree   own worktree ../smss-<service>, so several
#                                                   services can run in parallel on one machine
#
# - contract ticket #01 open  -> contracts/<service>/CC-NNN-publish-<service>
# - otherwise                 -> <service>/<first REQ-ID of the READY set>-<slug>
# - only pending CCs          -> <service>/CC-NNN-adopt
# Already on a branch of this service? Keep it (rebased on origin/main if clean).
# Also enables the scope-check pre-push hook (git config core.hooksPath .githooks) if unset.
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
# shellcheck source=lib/packages.sh
. "$ROOT/scripts/lib/packages.sh"

die() { echo "start-service: $*" >&2; exit 1; }

PKG=""; WORKTREE=0
for a in "$@"; do
  case "$a" in
    --worktree) WORKTREE=1 ;;
    -h|--help)  sed -n 2,12p "$0"; exit 0 ;;
    *)          PKG="$a" ;;
  esac
done
if [ -z "$PKG" ]; then
  REL="$(git rev-parse --show-prefix)"; REL="${REL%/}"
  PKG="$(pkg_from_path "$REL")" || die "run inside a service directory or pass a service name"
fi
DIR="$(pkg_dir "$PKG")" || die "unknown service '$PKG'"
cd "$ROOT"

# Scope-check hook for every push (shared by all worktrees of this clone).
if [ -z "$(git config --get core.hooksPath || true)" ]; then
  git config core.hooksPath .githooks
  echo "start-service: enabled the scope-check pre-push hook (core.hooksPath=.githooks)."
fi

git fetch -q origin 2>/dev/null || echo "start-service: warning - git fetch failed, using local origin/main"
BASE="origin/main"; git rev-parse --verify -q "$BASE" >/dev/null || BASE="main"

# next_branch: the branch the next run of $PKG needs, judged from the current working tree.
next_branch() {
  local status contract next_cc first has_cc f slug req
  status="$(scripts/service-status.sh "$PKG" --porcelain)"
  contract="$(echo "$status" | awk '$1=="CONTRACT"{print $2}')"
  next_cc="$(echo "$status" | awk '$1=="NEXT_CC"{print $2}')"
  first="$(echo "$status" | awk '$1=="READY"{print $2; exit}')"
  has_cc="$(echo "$status" | awk '$1=="CC"{print $2; exit}')"
  if [ "$contract" = "open" ]; then
    echo "contracts/$PKG/CC-$next_cc-publish-$PKG"
  elif [ -n "$first" ]; then
    f="$(ls "$DIR/issues/$first-"*.md | head -1)"
    slug="$(basename "$f" .md)"; slug="${slug#"$first"-}"; slug="$(echo "$slug" | cut -c1-40 | sed 's/-$//')"
    req="$(grep -m1 '^\*\*Requirements:\*\*' "$f" | grep -oE '[A-Z]+(-[A-Z0-9]+)+-[0-9]{3}' | head -1 || true)"
    echo "$PKG/${req:-T$first}-$slug"
  elif [ -n "$has_cc" ]; then
    echo "$PKG/$has_cc-adopt"
  else
    scripts/service-status.sh "$PKG" >&2
    return 1
  fi
}

# --- worktree mode ------------------------------------------------------------------------
if [ "$WORKTREE" = 1 ]; then
  WT="${WORKTREE_DIR:-$(dirname "$ROOT")/smss-$PKG}"
  if [ -d "$WT" ]; then
    echo "start-service: worktree $WT already exists (branch $(git -C "$WT" rev-parse --abbrev-ref HEAD)); keeping it."
  else
    git worktree add -q --detach "$WT" "$BASE"
    NEW="$(cd "$WT" && next_branch)" || { git worktree remove --force "$WT"; \
      die "nothing to build in $PKG right now (no READY tickets, no pending CCs). Pick another service."; }
    if git rev-parse --verify -q "refs/heads/$NEW" >/dev/null; then
      git -C "$WT" switch -q "$NEW"
      echo "start-service: worktree $WT on existing $NEW"
    else
      git -C "$WT" switch -q -c "$NEW"
      echo "start-service: worktree $WT on new $NEW from $BASE"
    fi
  fi
  echo "Next: cd $WT/$DIR && claude    # then /implement-spec"
  exit 0
fi

# --- this checkout --------------------------------------------------------------------------
BRANCH="$(git rev-parse --abbrev-ref HEAD)"
DIRTY="$(git status --porcelain --untracked-files=no)"

case "$BRANCH" in
  "$PKG"/*|"contracts/$PKG"/*)
    echo "start-service: already on $BRANCH; keeping it."
    if [ -z "$DIRTY" ] && ! git merge-base --is-ancestor "$BASE" HEAD; then
      git rebase -q "$BASE" || die "rebase on $BASE failed; resolve it, then rerun"
      echo "start-service: rebased on $BASE."
    fi
    exit 0 ;;
  main|master) ;;
  *) die "on '$BRANCH', which belongs to another service or run. Finish or park it first (git switch main),
or start this service in its own worktree: scripts/start-service.sh $PKG --worktree" ;;
esac

[ -z "$DIRTY" ] || die "uncommitted changes on $BRANCH. Commit or stash them first."
git merge -q --ff-only "$BASE" 2>/dev/null || die "local main has diverged from $BASE; fix main first"

NEW="$(next_branch)" || die "nothing to build in $PKG right now (no READY tickets, no pending CCs). Pick another service."

if git rev-parse --verify -q "refs/heads/$NEW" >/dev/null; then
  git switch -q "$NEW"
  echo "start-service: switched to existing $NEW"
else
  git switch -q -c "$NEW" "$BASE"
  echo "start-service: created $NEW from $BASE"
fi
