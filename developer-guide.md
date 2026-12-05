# Developer guide: implementing a service

You build **one service at a time per machine**. Go into the service's directory, start Claude Code (or Codex) and run `/implement-spec`. It builds **all of the service's tickets that can be built now**: it puts you on the right branch, builds the tickets with subagents, checks the result and writes the MR description. You review, push and merge. Tickets still waiting on another service's work are listed; run `/implement-spec` again after that work merges.

The team setup (owners, CODEOWNERS, MR approvals) is in `CLAUDE-CODE-TEAM-GUIDE.md`. How `/implement-spec` applies to this repo (scope, branch, contract-first, closing) is in `docs/agents/implement-spec.md`. The root `CLAUDE.md` and `AGENTS.md` point the agent there.

---

# Part 1: Quick start

## One-time setup
```bash
git clone <repo> ~/Projects/smss-services && cd ~/Projects/smss-services
scripts/install-hooks.sh     # pre-push scope check
npx skills add mattpocock/skills   # implement-spec, tdd, code-review (Claude Code and Codex)
claude                       # accept workspace trust once, then /exit
```
Don't run `/setup-matt-pocock-skills`. The repo is already configured: see the root `CLAUDE.md` *Agent skills* section and `docs/agents/`.

## The loop (one service run)
```bash
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh finance      # optional: what's ready, what's blocked
cd services/finance && claude          # or: codex
```
```text
> /implement-spec                      # Codex: $implement-spec
```
Then:
1. **Confirm the ticket list** it shows you. You can narrow it.
2. **Answer questions** while it runs and approve tool prompts.
3. **Review** the diff and the final report (§Review).
4. **Push and merge:** `git push -u origin HEAD`, open the GitLab MR (paste the printed description), merge.
5. **Back to main:** `git switch main && git pull`. Run `/implement-spec` again in a **new** session for the remaining tickets, or move to another service.

## What `/implement-spec` does here
| Before (manual) | Now |
|---|---|
| Pick a slice in `.scratch/INDEX.md`, check every cross-package blocker | `scripts/service-status.sh` lists READY and BLOCKED tickets. A blocker counts as done when its ticket says `**Status:** done` on `origin/main` |
| Create a worktree, branch name, copy `.env` | `scripts/start-service.sh` creates the branch in your checkout |
| Run the contract ticket #01 first, on a separate branch | Done automatically: if #01 is open, the run is a contract run on `contracts/<service>/CC-NNN-…` and stops so you can merge it first |
| Find and adopt `PENDING` lines in `CONTRACT-CHANGES.md` | Adopted before any new ticket |
| Paste prompt templates A/B/C | Not needed: `docs/agents/implement-spec.md` gives the skill the tracker, scope, branch and concurrency rules |
| Build, scope check, ticket check, worktree cleanup | `scripts/finish-service.sh`, which also prints the MR description |

## Choosing a service
- **Wave order** (`README.md` → *Build order*):
  - Wave 0: platform-compose, smss-chassis, smss-loan-math;
  - Wave 1: platform services;
  - Wave 2: business services and channels;
  - Wave 3: sector-reports, migration-service, qa-e2e.
- **Contract tickets first.** Early on, every service's #01 ("Publish the contract") is ready. Run them one service at a time and merge each before the next.
- **Nothing ready?** If `scripts/service-status.sh <service>` shows no READY tickets and no pending CCs, pick another service; its blockers aren't merged yet.
- **Libraries** publish versions, and services pin them (D-16, D-17). Never use a `project(...)` dependency.

## While it runs
- **Do:** answer its questions. If a regulatory value or behaviour is unclear, it stops and asks; don't let it guess.
- **Don't:** edit files yourself, switch branches, or start a second run on this machine.
- **Machine budget (16 GB / 8 cores):**
  - The run keeps at most 2 implementers (3 for libraries and apps).
  - Keep one shared infra stack: `docker compose -f deploy/docker-compose.yml up -d` for infra only.
  - Stop services you aren't testing.
- **Fresh context:** one run per session. Use `/clear` or a new session for the next run.

## Review
You review every MR; the command's own code-review pass doesn't replace yours.
- **Look hardest at:** money, tenancy/RLS, outbox plus entity in one transaction, idempotency, state machines, and any change to `CONTRACT-CHANGES.md` (right consumers? right kind?).
- **Tests:** each closed ticket's acceptance boxes match a real test named after its requirement ID.
- **Checklist:** `CLAUDE-CODE-TEAM-GUIDE.md` §7.
- **Optional second opinion:** have Codex review the branch against the service `AGENTS.md` Definition of done. Read its findings; don't apply them blindly.
- **Repeated mistakes:** if agents make the same mistake twice, fix the service's `CLAUDE.md`/`AGENTS.md` in that service's branch, not the prompt.

---

# Part 2: Reference

## A. Branches and scope (enforced by `scripts/check-scope.sh`, run by the pre-push hook)
| Branch | Pattern | May change |
|---|---|---|
| Service | `<service>/<REQ-ID>-short-name` | the service's directory, `.scratch/<service>/`, its own lines in `CONTRACT-CHANGES.md`, new rows in `contracts/CHANGE-REQUESTS.md` |
| Contract | `contracts/<owner>/CC-NNN-short-name` | `contracts/<owner>/`, the owner's `CONTRACTS.md`, `CONTRACT-CHANGES.md`, `contracts/CONTRACTS-INDEX.md`, `.scratch/<owner>/` |

- `<service>` is the name in the root `CLAUDE.md` table, for example `finance`, `dfa-mobile`, `qa-e2e`, `platform-compose`.
- Subagent branches and worktrees (`.claude/worktrees/`) stay local and are removed by the run.
- `.scratch/INDEX.md` and other services' tickets are out of scope for every branch.

## B. Contract change protocol
**Owner publishing a change** (the producer of the API or event):
1. Don't change the contract on a service branch; the hook rejects it. Commit or park your service work, then `git switch main && git pull && git switch -c contracts/<owner>/CC-NNN-short-name`. NNN is the next free number (`service-status.sh` prints it).
2. Change only `contracts/<owner>/…`, the owner's `CONTRACTS.md`, `CONTRACTS-INDEX.md` (if an endpoint, event or consumer row changes), and `CONTRACT-CHANGES.md`. In the ledger, add a summary row plus a `### CC-NNN` section with one `PENDING` line per consumer.
3. Pick the kind:
   - **ADDITIVE** (default): new optional fields, endpoints or events.
   - **BREAKING:** a new version (`/v2/...` or event `schemaVersion`). The old one is served until every consumer is `DONE`; removing it is a later `DEPRECATION` CC.
   - If a decision changes, add a `DECISIONS.md` entry in the same MR.
4. Merge the contract MR first, then rebase the owner's service branch and implement it.

**Consumer adopting a change:** automatic. The next `/implement-spec` run of that service finds its `PENDING` line and moves it `IN-PROGRESS` → `DONE — <commit>` (or `N/A — <reason>`), with commits `CC-004 FR-FIN-020: …`. If an already-finished service has nothing else to build, the run creates a `<service>/CC-NNN-adopt` branch for it.

**Closing a CC:** when every consumer line is `DONE`/`N/A`, set the summary status to `ADOPTED` in a tiny `contracts/<owner>/CC-NNN-adopted` branch. For a BREAKING change, then open the `DEPRECATION` CC.

**Consumer needs something the contract lacks:** the agent adds a row to `contracts/CHANGE-REQUESTS.md`, stubs it behind an interface in the `client` layer and carries on. The run's final report lists these. The owner turns each into a CC (above) and fills in the request's `MR` column.

**Why it works:**
- `main` always holds the current contract, and every branch starts from it.
- The ledger is append-only, one line per consumer, so it merges line by line.
- The scope check makes the boundaries mechanical rather than a matter of agent discipline.

## C. Integrating to main
- **One MR per run.** Merge it before the next run, so the next run starts from a `main` that has it.
- **Merge order:** contract MR → service MR.
- **Keep `main` green:** `finish-service.sh` builds the service before you push.
- **`CONTRACT-CHANGES.md` rebase conflict:** keep both sides. If two CCs took the same number, the one merged second renumbers (section, summary row, commit messages).
- **Shared root files** (`settings.gradle.kts`, `deploy/docker-compose.yml`, root `CLAUDE.md`, `DECISIONS.md`, `.scratch/INDEX.md`): change them only in a dedicated branch (platform-compose, or an architecture/doc branch pushed with `SCOPE_CHECK_SKIP=1` and the reason in the MR). Never in an `/implement-spec` run.
- **CI backstop:** once a wave is done, a GitLab CI job can run `scripts/check-scope.sh origin/main` on every MR.

## D. Scripts
| Script | Use |
|---|---|
| `scripts/service-status.sh [service] [--porcelain]` | READY / BLOCKED tickets, pending CCs, next CC number. Read-only. `STATUS_REF=<ref>` checks blockers against another ref |
| `scripts/start-service.sh [service]` | From a clean `main`: creates the contract or service branch for the next run. On an existing branch of that service: keeps it |
| `scripts/finish-service.sh [--skip-build]` | Build, scope check, ticket check, worktree check, then prints the MR description |
| `scripts/check-scope.sh [base]` | The branch-scope rule (also the pre-push hook) |

The package → directory map is in `scripts/lib/packages.sh`; keep it in sync with the root `CLAUDE.md` table.

## E. Useful prompts (inside a run's session)
- **Raise a change request:** "We need X from <owner>'s contract. Don't change their files. Add a row to `contracts/CHANGE-REQUESTS.md` with the requirement ID, then continue with a stub behind an interface in our `client` layer."
- **Self-review before the MR:** "Review `git diff origin/main...HEAD` against the Definition of done in AGENTS.md, the root CLAUDE.md non-negotiables and the acceptance boxes of every ticket closed in this run. List the gaps; don't fix them yet."
- **Plan check first** (recommended for money, RLS, state machines or posting): run `/implement-spec` in plan mode, or say "list the tickets, their order, the decisions that apply and the tests per acceptance criterion; don't edit anything".

## F. Other agents (Codex and others)
- Codex reads the `AGENTS.md` files from the repo root down to its working directory. Start it in the service directory and run `$implement-spec` (or say "implement this service with implement-spec").
- The root `AGENTS.md` points it at `docs/agents/implement-spec.md`. Without subagents it builds the tickets one at a time.

## G. Troubleshooting
| Symptom | Fix |
|---|---|
| `start-service: uncommitted changes` / `on '<branch>', which belongs to another service` | Commit or stash, finish that MR, then `git switch main` |
| `nothing to build in <service> right now` | Its blockers aren't on `main` yet. Pick another service |
| The skill says to run `/setup-matt-pocock-skills` | It didn't see the repo config. Start the session inside the repo and check that the root `CLAUDE.md` has its *Agent skills* section. Don't run the setup (it edits the root `CLAUDE.md`) |
| It starts tickets that are BLOCKED, or skips the branch or contract step | Tell it: "follow `docs/agents/implement-spec.md`" |
| A ticket stalls on another service's unmerged work | Tell the session to drop it. It stays open and appears as BLOCKED or READY next time |
| The agent edited another service or its tickets | `git restore` those files; log a change request if it was really needed. The hook blocks the push anyway |
| Hook: "service branch changes contracts/…" | Move it to a `contracts/<pkg>/CC-…` branch (§B); `git restore --source=origin/main contracts/<pkg>` on the service branch |
| Hook rejects the branch name | `git branch -m <service>/<REQ-ID>-name` |
| `finish-service.sh` lists leftover worktrees | `git worktree remove <path>`, then `git worktree prune` |
| Docker runs out of memory | Ask the session for 1 implementer at a time; one shared infra stack; stop services you aren't testing |
| The session loses the thread | `/clear`, then `/implement-spec` again. It keeps the branch, and tickets already `done` drop out of the READY list |
| A consumer quietly breaks after a merge | A contract changed without a CC, or a BREAKING change wasn't versioned. Revert, then redo it through §B |
| You need a deliberate cross-cutting change (root files) | A dedicated branch, `SCOPE_CHECK_SKIP=1 git push`, and the reason in the MR |

If this workflow becomes binding, add a `DECISIONS.md` entry (next D-number) that references this guide, the way D-34 references the team guide.
