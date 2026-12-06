# Developer guide: implementing a service

You build **one service at a time per machine**. Go into the service's directory, start Claude Code (or Codex) and run `/implement-spec`. It builds **all of the service's tickets that can be built now**: it puts you on the right branch, builds the tickets with subagents, checks the result and writes the MR description. You review, push and merge. Tickets still waiting on another service's work are listed; run `/implement-spec` again after that work merges.

The team setup (owners, CODEOWNERS, MR approvals) is in `CLAUDE-CODE-TEAM-GUIDE.md`. How `/implement-spec` applies to this repo (scope, branch, contract-first, closing) is in `docs/agents/implement-spec.md`. The root `CLAUDE.md` and `AGENTS.md` point the agent there.

---

# Part 1: Quick start

## One-time setup
```bash
git clone <repo> ~/Projects/smss-services && cd ~/Projects/smss-services
npx skills add mattpocock/skills   # implement-spec, tdd, code-review (Claude Code and Codex)
git config core.hooksPath .githooks  # scope-check pre-push hook (start-service.sh also sets it)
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

## Start a specific service
Every service has its own `SPEC.md`, tickets (`issues/`) and contracts (`contracts/`, `CONTRACTS.md`), so a run stays inside that service's directory. Copy the block for your service from **§H**. Each block has the same four steps:
```bash
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh <service>     # READY / BLOCKED tickets, pending CCs to adopt
scripts/start-service.sh <service>      # creates the branch (below)
cd <pkg-dir> && claude                  # then type: /implement-spec
```
`start-service.sh` picks the branch for you:

| Service state | Branch created | The run does |
|---|---|---|
| Ticket #01 (publish the contract) open | `contracts/<service>/CC-NNN-publish-<service>` | contract files and a `CC-NNN` ledger entry only; merge it before the next run |
| READY tickets | `<service>/<REQ-ID>-<slug>` (first READY ticket) | adopts pending CCs, then builds every READY ticket |
| Only pending CCs | `<service>/CC-NNN-adopt` | adopts the CCs |

When the run ends:
```bash
scripts/finish-service.sh               # build, scope check, ticket check, MR description
git push -u origin HEAD                 # the pre-push hook re-runs the scope check
```

## Several services in parallel
- **Different developers:** each works in their own clone on their own service, using the blocks in §H. The only files two services can both touch are `CONTRACT-CHANGES.md` (one line per consumer), `contracts/CHANGE-REQUESTS.md` (new rows only) and, on contract branches, `contracts/CONTRACTS-INDEX.md`. Rebase conflicts there are resolved by keeping both sides (§C).
- **One developer, several services:** give each service its own worktree and terminal. The main checkout stays on `main`.
  ```bash
  cd ~/Projects/smss-services && git switch main && git pull
  scripts/start-service.sh finance --worktree       # creates ../smss-finance on the right branch
  cd ../smss-finance/services/finance && claude     # then: /implement-spec
  # second terminal
  scripts/start-service.sh collections --worktree
  cd ../smss-collections/services/collections && claude
  ```
  At most 2 Testcontainers services at once on 16 GB, with one shared infra stack. After the MR merges: `git worktree remove ../smss-finance`.
- **Two contract runs at the same time** both take the next free CC number. The one merged second renumbers (§C).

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
- **Don't:** edit files yourself, switch branches, or start a second run in the same checkout (use `--worktree`, above).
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

## A. Branches and scope (checked by `scripts/check-scope.sh` and the pre-push hook)
| Branch | Pattern | May change |
|---|---|---|
| Service | `<service>/<REQ-ID>-short-name` | the service's directory (tickets in `<pkg-dir>/issues/` included; not `<pkg-dir>/contracts/` or `CONTRACTS.md`); its own `- [ ] <service>:` lines in `CONTRACT-CHANGES.md`; **new** rows in `contracts/CHANGE-REQUESTS.md` whose *Requested by* is this service (no edits to existing rows) |
| Contract | `contracts/<owner>/CC-NNN-short-name` | `<pkg-dir>/contracts/`, the owner's `CONTRACTS.md`, `<pkg-dir>/issues/`, `contracts/CONTRACTS-INDEX.md`; in `CONTRACT-CHANGES.md` its own new `### CC-NNN` section and its own summary rows (other lines are append-only); in `contracts/CHANGE-REQUESTS.md` only rows whose *Owner* lists this package (to set *Status* / *MR*) |
| Root | `root/<topic>` | anything; for deliberate cross-cutting changes to root/shared files, made by hand outside any `/implement-spec` run. The check warns when it touches a package directory, so that package's owner reviews it |

- `<service>` is the name in the root `CLAUDE.md` table, for example `finance`, `dfa-mobile`, `qa-e2e`, `platform-compose`.
- **Enforcement:** `.githooks/pre-push` runs the scope check on every branch you push and blocks the push on a violation. It is enabled by `git config core.hooksPath .githooks`, which `start-service.sh` sets. `SCOPE_CHECK_SKIP=1 git push` bypasses it; use that only for a reviewed exception.
- Subagent branches and worktrees (`.claude/worktrees/`) stay local and are removed by the run.
- `.scratch/INDEX.md` and other services' tickets are out of scope for every branch.

## B. Contract change protocol
**Owner publishing a change** (the producer of the API or event):
1. Don't change the contract on a service branch; the scope check rejects it. Commit or park your service work, then `git switch main && git pull && git switch -c contracts/<owner>/CC-NNN-short-name`. NNN is the next free number (`service-status.sh` prints it).
2. Change only `<pkg-dir>/contracts/…`, the owner's `CONTRACTS.md`, `CONTRACTS-INDEX.md` (if an endpoint, event or consumer row changes), and `CONTRACT-CHANGES.md`. In the ledger, add a summary row plus a `### CC-NNN` section with one `PENDING` line per consumer.
3. Pick the kind:
   - **ADDITIVE** (default): new optional fields, endpoints or events.
   - **BREAKING:** a new version (`/v2/...` or event `schemaVersion`). The old one is served until every consumer is `DONE`; removing it is a later `DEPRECATION` CC.
   - If a decision changes, add a `DECISIONS.md` entry in the same MR.
4. Merge the contract MR first, then rebase the owner's service branch and implement it.

**Consumer adopting a change:** automatic. The next `/implement-spec` run of that service finds its `PENDING` line and moves it `IN-PROGRESS` → `DONE — <commit>` (or `N/A — <reason>`), with commits `CC-004 FR-FIN-020: …`. If an already-finished service has nothing else to build, the run creates a `<service>/CC-NNN-adopt` branch for it.

**Closing a CC:** when every consumer line is `DONE`/`N/A`, set the summary status to `ADOPTED` in a tiny `contracts/<owner>/CC-NNN-adopted` branch. For a BREAKING change, then open the `DEPRECATION` CC.

**Consumer needs something the contract lacks:** the agent adds a row to `contracts/CHANGE-REQUESTS.md` (*Requested by* = this service, *Status* `OPEN`), stubs it behind an interface in the `client` layer and carries on. The run's final report lists these. The owner turns each into a CC (above). In the same contract branch, the owner sets that row's *Status* to `RESOLVED: CC-NNN` and fills in its `MR` column. Only the owner may edit a row after it is added.

**Why it works:**
- `main` always holds the current contract, and every branch starts from it.
- The ledger is append-only, one line per consumer, so it merges line by line.
- The scope check makes the boundaries mechanical rather than a matter of agent discipline.

## C. Integrating to main
- **One MR per run.** Merge it before the next run, so the next run starts from a `main` that has it.
- **Merge order:** contract MR → service MR.
- **Keep `main` green:** `finish-service.sh` builds the service before you push.
- **`CONTRACT-CHANGES.md` rebase conflict:** keep both sides. If two CCs took the same number, the one merged second renumbers (section, summary row, commit messages).
- **Shared root files** (`settings.gradle.kts`, `deploy/docker-compose.yml`, root `CLAUDE.md`, `DECISIONS.md`, `.scratch/INDEX.md`): change them by hand on a `root/<topic>` branch, outside any `/implement-spec` run. Never inside one.
- **CI backstop:** once a wave is done, a GitLab CI job can run `scripts/check-scope.sh origin/main` on every MR.

## D. Scripts
| Script | Use |
|---|---|
| `scripts/service-status.sh [service] [--porcelain]` | READY / BLOCKED tickets, pending CCs, next CC number. Read-only. `STATUS_REF=<ref>` checks blockers against another ref |
| `scripts/start-service.sh [service] [--worktree]` | From a clean `main`: creates the contract or service branch for the next run. On an existing branch of that service: keeps it. `--worktree`: creates `../smss-<service>` on that branch instead, so several services can run side by side. Also enables the pre-push hook |
| `scripts/finish-service.sh [--skip-build]` | Build, scope check, ticket check, worktree check, then prints the MR description |
| `scripts/check-scope.sh [base] [ref] [branch]` | The branch-scope rule. `finish-service.sh` and `.githooks/pre-push` run it. Run it yourself before pushing a branch you edited by hand |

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
| The agent edited another service or its tickets | `git restore` those files; log a change request if it was really needed. `scripts/check-scope.sh` flags it |
| Scope check: "service branch changes contracts/…" | Move it to a `contracts/<pkg>/CC-…` branch (§B); `git restore --source=origin/main <pkg-dir>/contracts` on the service branch |
| Scope check rejects the branch name | `git branch -m <service>/<REQ-ID>-name` |
| `finish-service.sh` lists leftover worktrees | `git worktree remove <path>`, then `git worktree prune` |
| Docker runs out of memory | Ask the session for 1 implementer at a time; one shared infra stack; stop services you aren't testing |
| The session loses the thread | `/clear`, then `/implement-spec` again. It keeps the branch, and tickets already `done` drop out of the READY list |
| A consumer quietly breaks after a merge | A contract changed without a CC, or a BREAKING change wasn't versioned. Revert, then redo it through §B |
| You need a deliberate cross-cutting change (root files) | Make it by hand on a `root/<topic>` branch, outside an `/implement-spec` run |
| `pre-push: push blocked` | Read the `check-scope: FAIL` lines above it. Move out-of-scope edits to the owning package's branch, or raise a change request |
| Scope check: "changes contracts/CHANGE-REQUESTS.md outside its rights" | A service branch may only add rows that it requests. Only the owner edits an existing row, on its contract branch |
| Scope check: "branch '…' does not follow …" | Rename it: `git branch -m <service>/<REQ-ID>-name`, or `root/<topic>` for cross-cutting work |
| `start-service: on '<branch>', which belongs to another service` and you want both | `scripts/start-service.sh <service> --worktree` |

## H. Copy-paste commands per service
Run from the repo root on a clean `main`. `start-service.sh` names the branch (see *Start a specific service*); for a parallel run, use `--worktree` and `cd ../smss-<service>/<pkg-dir>` instead. Finish every run with `scripts/finish-service.sh`, then `git push -u origin HEAD`.
Within a wave the order is free; across waves, contracts (ticket #01) come first (`README.md` → *Build order*).

### Wave 0: foundations

```bash
# platform-compose (deploy)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh platform-compose
scripts/start-service.sh platform-compose
cd deploy && claude    # then type: /implement-spec
```

```bash
# smss-chassis (libs/smss-chassis)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh smss-chassis
scripts/start-service.sh smss-chassis
cd libs/smss-chassis && claude    # then type: /implement-spec
```

```bash
# smss-loan-math (libs/smss-loan-math)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh smss-loan-math
scripts/start-service.sh smss-loan-math
cd libs/smss-loan-math && claude    # then type: /implement-spec
```

### Wave 1: platform services

```bash
# cdc-relay (services/cdc-relay)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh cdc-relay
scripts/start-service.sh cdc-relay
cd services/cdc-relay && claude    # then type: /implement-spec
```

```bash
# institution-iam (services/institution-iam)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh institution-iam
scripts/start-service.sh institution-iam
cd services/institution-iam && claude    # then type: /implement-spec
```

```bash
# rule-engine (services/rule-engine)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh rule-engine
scripts/start-service.sh rule-engine
cd services/rule-engine && claude    # then type: /implement-spec
```

```bash
# payment-tracker (services/payment-tracker)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh payment-tracker
scripts/start-service.sh payment-tracker
cd services/payment-tracker && claude    # then type: /implement-spec
```

```bash
# integration-hub (services/integration-hub)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh integration-hub
scripts/start-service.sh integration-hub
cd services/integration-hub && claude    # then type: /implement-spec
```

```bash
# provider-sim (services/provider-sim)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh provider-sim
scripts/start-service.sh provider-sim
cd services/provider-sim && claude    # then type: /implement-spec
```

```bash
# notifications (services/notifications)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh notifications
scripts/start-service.sh notifications
cd services/notifications && claude    # then type: /implement-spec
```

```bash
# documents (services/documents)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh documents
scripts/start-service.sh documents
cd services/documents && claude    # then type: /implement-spec
```

```bash
# audit (services/audit)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh audit
scripts/start-service.sh audit
cd services/audit && claude    # then type: /implement-spec
```

```bash
# exceptions-recon (services/exceptions-recon)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh exceptions-recon
scripts/start-service.sh exceptions-recon
cd services/exceptions-recon && claude    # then type: /implement-spec
```

### Wave 2: business services and channels

```bash
# customer-origination (services/customer-origination)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh customer-origination
scripts/start-service.sh customer-origination
cd services/customer-origination && claude    # then type: /implement-spec
```

```bash
# loan-servicing (services/loan-servicing)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh loan-servicing
scripts/start-service.sh loan-servicing
cd services/loan-servicing && claude    # then type: /implement-spec
```

```bash
# collections (services/collections)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh collections
scripts/start-service.sh collections
cd services/collections && claude    # then type: /implement-spec
```

```bash
# finance (services/finance)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh finance
scripts/start-service.sh finance
cd services/finance && claude    # then type: /implement-spec
```

```bash
# compliance-reporting (services/compliance-reporting)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh compliance-reporting
scripts/start-service.sh compliance-reporting
cd services/compliance-reporting && claude    # then type: /implement-spec
```

```bash
# aml (services/aml)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh aml
scripts/start-service.sh aml
cd services/aml && claude    # then type: /implement-spec
```

```bash
# web-workspace (apps/web-workspace)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh web-workspace
scripts/start-service.sh web-workspace
cd apps/web-workspace && claude    # then type: /implement-spec
```

```bash
# dfa-mobile (apps/dfa-android)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh dfa-mobile
scripts/start-service.sh dfa-mobile
cd apps/dfa-android && claude    # then type: /implement-spec
```

### Wave 3: cross-cutting consumers and acceptance

```bash
# sector-reports (services/sector-reports)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh sector-reports
scripts/start-service.sh sector-reports
cd services/sector-reports && claude    # then type: /implement-spec
```

```bash
# migration-service (services/migration-service)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh migration-service
scripts/start-service.sh migration-service
cd services/migration-service && claude    # then type: /implement-spec
```

```bash
# qa-e2e (tests/e2e)
cd ~/Projects/smss-services && git switch main && git pull
scripts/service-status.sh qa-e2e
scripts/start-service.sh qa-e2e
cd tests/e2e && claude    # then type: /implement-spec
```

If this workflow becomes binding, add a `DECISIONS.md` entry (next D-number) that references this guide, the way D-34 references the team guide.
