# SMSS – instructions for coding agents (Codex and others)

Read `CLAUDE.md` in this directory first. All its rules apply to you; this file only repeats the ones you must not miss. The `AGENTS.md` of the service you work in adds its scope and the Definition of done.

## Scope
- One service per session, on its own branch: `<service>/<REQ-ID>-short-name` (one service per machine, so the branch lives in the main checkout).
- When running `/implement-spec` or asked to implement a service, follow `docs/agents/implement-spec.md`.
- Edit only that service's directory (the table in `CLAUDE.md` lists every service, including libraries and apps).
- Never edit another service's code or contract. If you need something from it, add a row to `contracts/CHANGE-REQUESTS.md` and continue against the current contract.
- Before finishing a service branch, run `scripts/check-scope.sh`; it must pass.

## Contract changes (`CONTRACT-CHANGES.md`, see `developer-guide.md` §6)
1. **Session start:** `git fetch origin && git rebase origin/main`, then read `CONTRACT-CHANGES.md` and list every CC whose line for your service is `PENDING` or `IN-PROGRESS`. Adopt those before new work.
2. **Adopting:** implement inside your service only, with tests. Change only your own `- [ ] <service>:` line (`IN-PROGRESS — <branch>` → `DONE — <commit>` or `N/A — <reason>`). Put the CC ID in the commit message.
3. **Publishing (owner only):** never inside a service branch. Use a branch `contracts/<owner>/CC-NNN-short-name` that changes only `<pkg-dir>/contracts/`, the owner's `CONTRACTS.md`, `contracts/CONTRACTS-INDEX.md` and a new `### CC-NNN` section in `CONTRACT-CHANGES.md` (copy the CC-000 format, one `PENDING` line per consumer). Additive by default; breaking changes get a new version, and the old version stays until all consumers are `DONE`.
4. Never delete or rewrite a past CC section.
