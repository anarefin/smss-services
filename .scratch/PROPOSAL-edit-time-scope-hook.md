# Proposal: block out-of-scope edits as they happen (Claude Code PreToolUse hook)

**Status:** needs-triage
**Owner:** root tooling (`scripts/`, `.claude/settings.json`). Changes only by MR (root `CLAUDE.md`).
**Source:** BitsPay comparison, 2026-12-06 (`tools/check_protected.sh --hook`).

## Problem
`scripts/check-scope.sh` catches a branch that touched another package only at the end, inside `scripts/finish-service.sh`. By then an agent may have spent a whole session building on an edit it should never have made, such as another package's contract or ticket.

## Proposal
Add `scripts/check-scope-hook.sh` and register it as a Claude Code `PreToolUse` hook for `Edit|Write|NotebookEdit` in the committed `.claude/settings.json`.
1. Read the tool input JSON from stdin and take `file_path`, made repo-relative.
2. Derive the branch's package from the branch name, using the same rules as `check-scope.sh`: `<service>/<REQ-ID>-…` or `contracts/<service>/CC-NNN-…`. On `main` or any other branch, allow everything and exit 0 (opt-in by branch, as BitsPay uses `ISOLATE=1`).
3. Map the path to its package with `pkg_from_path` from `scripts/lib/packages.sh`.
4. Exit 2 (block) with a one-line reason when either of these is true:
   - the path belongs to another package;
   - the path is a root file the package may not change: root `CLAUDE.md`, `settings.gradle.kts` or `deploy/docker-compose.yml` (unless the package is platform-compose).
5. Allow the shared files a package legitimately edits:
   - its own ledger line in `CONTRACT-CHANGES.md`
   - `contracts/CHANGE-REQUESTS.md`
   - `.scratch/` and `CLAUDE.local.md`
6. Paths that can never be committed, such as `.env` files, are also blocked.

## Acceptance
- [ ] On branch `aml/FR-AML-001-x`, an edit to `services/aml/...` is allowed, and an edit to `services/finance/...` is blocked with a message naming the owner package.
- [ ] On `contracts/aml/CC-012-x`, edits to `services/aml/contracts/`, `contracts/CONTRACTS-INDEX.md` and `CONTRACT-CHANGES.md` are allowed.
- [ ] On `main`, nothing is blocked.
- [ ] Bats or shell tests cover each case; the hook adds under 100 ms per edit.
- [ ] `check-scope.sh` stays as the final gate; the hook only gives earlier feedback.
