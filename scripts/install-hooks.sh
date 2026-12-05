#!/usr/bin/env bash
# Point git at the repo's hooks (.githooks/). Run once per clone; worktrees share the setting.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
git config core.hooksPath .githooks
chmod +x .githooks/* scripts/*.sh
echo "Hooks installed: core.hooksPath=.githooks"
