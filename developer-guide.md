# Developer guide: one developer, many services in parallel with coding agents

This guide is for **one developer** building several SMSS services at the same time, each with its own coding agent (Claude Code, Codex or similar), all branched from `main`. The team setup (owners, CODEOWNERS, MR approvals) is in `CLAUDE-CODE-TEAM-GUIDE.md`. This guide covers how you run the agents yourself and how contract changes reach every service.

Three rules matter most:
1. **One service = one worktree = one branch = one agent session.** An agent never edits another service.
2. **Contracts are the only coupling.** A contract change goes in its own small branch, merges to `main` first, and is recorded in `CONTRACT-CHANGES.md`.
3. **Every consumer adopts every published change** and ticks its own line in `CONTRACT-CHANGES.md`. Pending lines are worked before new features.

---

## 1. Mental model

| Role | Who | Does |
|---|---|---|
| Orchestrator / reviewer | You | Picks the work, approves plans, reviews every diff, merges, keeps `main` green, resolves conflicts in shared files |
| Service agent | One Claude Code or Codex session | Works one requirement group in one service, in its own worktree, and stops at the service boundary |
| Contract agent | A short-lived session in a `contracts/<owner>/CC-…` branch | Changes one owner's contract and adds the ledger entry, nothing else |

What you're aiming for: agents do the typing in parallel, and you serialize the risky decisions (contracts, merges, money/tenancy logic).

Never:
- run two agents in the same worktree (they overwrite each other's files and the git index);
- run two agents on the same service at the same time, even in different worktrees (their branches will conflict);
- let an agent "quickly fix" something in another service. Log it as a change request instead (§6.3).

---

## 2. One-time setup

```bash
# 1. Create main once and push it (GitLab).
git init -b main && git add -A && git commit -m "chore: initial scaffold" && git push -u origin main

# 2. Install the scope-check pre-push hook (shared by all worktrees of this clone).
scripts/install-hooks.sh

# 3. Accept Claude Code's workspace trust once in the main checkout.
claude    # then /exit
```

Worktree layout: keep the main checkout clean (no agent works there) and put worktrees next to it.

```text
~/Projects/smss-services/            main checkout: fetch, review, merge only
~/Projects/smss-wt/finance/          agent 1 → finance/FR-FIN-010-posting-rules
~/Projects/smss-wt/loan-servicing/   agent 2 → loan-servicing/FR-LSV-021-backdated
~/Projects/smss-wt/contract-ls/      short-lived → contracts/loan-servicing/CC-004-penalty
```

```bash
git fetch origin
git worktree add ../smss-wt/finance -b finance/FR-FIN-010-posting-rules origin/main
cp .env ../smss-wt/finance/ 2>/dev/null || true      # manual worktrees don't copy .env
cd ../smss-wt/finance && claude                       # or: codex
```

You can also run `claude --worktree finance-fr-fin-010` from the main checkout. It copies the files listed in `.worktreeinclude`, but names the branch `worktree-…`. Rename it with `git branch -m finance/FR-FIN-010-…` before the first push; the hook rejects other names.

Branch names (the hook enforces them):

| Branch | Pattern | May change |
|---|---|---|
| Service | `<service>/<REQ-ID>-short-name` | the service's directory, its own lines in `CONTRACT-CHANGES.md`, new rows in `contracts/CHANGE-REQUESTS.md` |
| Contract | `contracts/<owner-service>/CC-NNN-short-name` | `contracts/<owner>/`, the owner's `CONTRACTS.md`, `CONTRACT-CHANGES.md`, `contracts/CONTRACTS-INDEX.md` |

`<service>` is the name in the root `CLAUDE.md` table. In this guide "service" means every unit listed there, including the libraries (`libs/`), `deploy/` (platform-compose), the apps and `tests/e2e` (for example `dfa-mobile`, `qa-e2e`, `platform-compose`).

**Codex and other agents:** Codex reads `AGENTS.md` files, from the repo root down to its working directory. The root `AGENTS.md` sends it to the root `CLAUDE.md` and the ledger protocol, and each service already has its own `AGENTS.md`. Start Codex inside the service worktree, the same way as Claude Code.

---

## 3. How many agents at once

- **2 to 4 active agents** is the practical limit for one reviewer. More than that, and the review queue becomes the bottleneck and quality drops.
- **Machine budget (16 GB / 8 cores for Docker):** run **one** shared Compose infra stack (`docker compose -f deploy/docker-compose.yml up -d` for infra only), and start only the service under test. Testcontainers runs from several worktrees at once can exhaust memory, so let one agent run the full `build` while the others write code and unit tests.
- Each worktree has its own Gradle `build/` directory; the Gradle cache in `~/.gradle` is shared, which is fine.
- Mix the kinds of work: one agent on a long implementation, one on tests or contract drafts, and you reviewing the third.
- `/clear` (or a new session) between requirements. A fresh, focused context beats a long one.

---

## 4. What to start, in what order

Follow the waves in `README.md` → *Build order*:

1. **Contracts first.** For each service you are about to start, its owner contract (`contracts/<pkg>/openapi.yaml`, event schemas) is drafted and merged as a contract branch. Run several contract agents in parallel; they don't overlap.
2. **Wave 0:** platform-compose, smss-chassis, smss-loan-math. The libraries publish versions, and services pin them (D-16, D-17); there are no `project(...)` dependencies.
3. **Waves 1 to 3:** start a service only once **the contracts it consumes are merged**. Against services that aren't built yet, code against the contract with stubs/WireMock or provider-sim.

A service is parallel-safe when it depends only on merged contracts and published library versions. If it depends on another service's unmerged branch, it isn't ready.

---

## 5. Session protocol (every agent, every session)

**Start**

```bash
git fetch origin && git rebase origin/main
```

Then the first prompt (template A in §9) makes the agent:
1. read `<service>/CLAUDE.md` (and with it `AGENTS.md`);
2. read `CONTRACT-CHANGES.md` and list every CC where this service's line is `PENDING` or `IN-PROGRESS`;
3. adopt those CCs (§6.2) **before** any new requirement work.

**Work:** plan → tests → code → build, using the loop in `CLAUDE-CODE-TEAM-GUIDE.md` §6. Use plan mode for anything touching money, tenancy, state machines or contracts.

**End**

```bash
./gradlew :services:<name>:build
scripts/check-scope.sh                 # also runs automatically on git push
git commit -m "FR-XXX-010: …"          # requirement IDs first; CC IDs too when adopting
git push -u origin HEAD
```

---

## 6. Contract change protocol

### 6.1 Owner: publishing a change

The service that **owns** the API or event (the producer) needs to change it.

1. **Pause** that service's branch. Don't change the contract inside it; the hook rejects that.
2. From `main`, create a contract worktree and branch:
   ```bash
   git worktree add ../smss-wt/contract-ls -b contracts/loan-servicing/CC-004-penalty-portion origin/main
   ```
3. In that branch, change only:
   - `contracts/<owner>/…` (OpenAPI, event JSON Schema, reporting view);
   - `<owner-dir>/CONTRACTS.md`, if the service's contract view changes;
   - `contracts/CONTRACTS-INDEX.md`, if an endpoint or event row changes (for example a new consumer);
   - `CONTRACT-CHANGES.md`: a summary row plus a `### CC-NNN` section with **one checklist line per consumer service**, all `PENDING`. Take the consumers from the event catalogue in `CONTRACTS-INDEX.md` and the consumers' `CONTRACTS.md`.
4. Choose the kind:
   - **ADDITIVE** (the default): new optional fields or new endpoints/events. Existing consumers keep working.
   - **BREAKING**: a new version (`/v2/...` path or event `schemaVersion` bump). The owner serves old **and** new until every consumer is `DONE`. Removing the old version is a later `DEPRECATION` CC.
   - If a decision changes, add a `DECISIONS.md` entry in the same MR.
5. Merge the contract MR to `main` first. It is small, so review it straight away.
6. Rebase the owner's service branch on `main` and implement the change there.

### 6.2 Consumer: adopting a change

1. At session start (after the rebase), the agent finds its `PENDING` line.
2. It sets its line to `IN-PROGRESS — <branch>`, implements the change **inside its own service only** (client/DTO/consumer/mapper plus tests), then sets it to `DONE — <commit>`. If the change doesn't affect this service, it sets `N/A — <reason>`.
3. Include the CC ID in the commit message: `CC-004 FR-FIN-020: post penalty portion to GL`.
4. When every consumer line is `DONE` or `N/A`, you (the orchestrator) set the summary status to `ADOPTED` in a tiny `contracts/<owner>/CC-NNN-adopted` branch. For BREAKING changes, then open the `DEPRECATION` CC.

Each consumer edits only its own line, so parallel consumer branches merge cleanly.

### 6.3 Consumer needs something the contract doesn't have

The consumer agent **must not** change the owner's contract or code. Instead:
1. add a row to `contracts/CHANGE-REQUESTS.md` (allowed on its service branch);
2. carry on against the current contract. Use a stub or feature flag for the missing part, or switch to other work;
3. you then open a contract branch for the owner (§6.1) that turns the request into a CC and fills in the `MR` column of the request row.

### 6.4 Why it works

- `main` always holds the current contract, and every service branch rebases onto it, so nobody codes against an unmerged contract.
- The ledger is append-only, plus one line per consumer, so parallel edits merge line by line.
- `scripts/check-scope.sh` makes the boundary mechanical rather than a matter of agent discipline.

---

## 7. Integrating to main

- **Small MRs:** one requirement group per MR. Merge at least daily, so rebases stay cheap.
- **Merge order** when several are ready: contract MRs → library versions → producers → consumers.
- **`main` stays green.** Build the service before merging. After merging a contract MR, rebase the open worktrees that consume it.
- **Rebase conflicts in `CONTRACT-CHANGES.md`:** keep both sides. If two CCs took the same number, the one merged second renumbers (in its section, the summary row and its commit messages).
- **Shared root files** (`settings.gradle.kts`, `deploy/docker-compose.yml`, root `CLAUDE.md`, `DECISIONS.md`): change them only in a dedicated branch of the owning service (platform-compose, or an architecture/doc branch with `SCOPE_CHECK_SKIP=1` and a note in the MR). Never change them from a service agent.
- When a whole wave is done, you can run a GitLab CI job that calls `scripts/check-scope.sh origin/main` on every MR, so the rule holds even if a hook was bypassed.

---

## 8. Review

- **You review every diff.** An agent's output is a contributor's work; use the MR checklist in `CLAUDE-CODE-TEAM-GUIDE.md` §7.
- **Cross-agent review** is cheap and catches different things. For example, have Codex review a Claude branch (or the other way round) against the service's `AGENTS.md` Definition of done and the root non-negotiables. Read its findings; don't apply them blindly.
- **Look hardest at** money, tenancy/RLS, outbox+entity in one transaction, idempotency, state machines, and any change to `CONTRACT-CHANGES.md` (correct consumer list? correct kind?).
- If an agent makes the same mistake twice, fix the instruction file (the service's `CLAUDE.md`/`AGENTS.md`) rather than the prompt.

---

## 9. Prompt templates

**A. Start a service session**
> We are working on the **finance** service in `services/finance/` on branch `finance/FR-FIN-010-posting-rules`. Read `services/finance/CLAUDE.md`. Then read `CONTRACT-CHANGES.md` and list every CC whose `finance:` line is PENDING or IN-PROGRESS. If there are any, plan their adoption first. Otherwise, plan FR-FIN-010: quote the requirement and acceptance criteria from SPEC.md, the decisions that apply, the files you will touch and the tests you will write. Don't edit anything yet.

**B. Adopt a contract change**
> Adopt CC-004 in finance. Read its section in `CONTRACT-CHANGES.md` and the changed files in `contracts/loan-servicing/`. Set the `finance:` line to IN-PROGRESS with this branch. Write the tests first, implement inside `services/finance/` only, run the build, then set the line to DONE with the commit hash. Don't touch any other line of the ledger.

**C. Publish a contract change (owner, in a `contracts/<owner>/CC-…` branch)**
> On this contract branch, change only the loan-servicing contract: add optional field `penaltyPortion` to `loan.RepaymentAllocated` (schema 1.0 → 1.1). Update `contracts/loan-servicing/`, `services/loan-servicing/CONTRACTS.md` and, if needed, `contracts/CONTRACTS-INDEX.md`. Append CC-NNN to `CONTRACT-CHANGES.md` (next free number) by copying the CC-000 format, with one PENDING line for every consumer listed in the event catalogue. Classify it ADDITIVE or BREAKING and explain why. Don't write service code. Run `scripts/check-scope.sh`.

**D. Raise a change request (consumer)**
> We need X from <owner>'s contract. Don't change their files. Add a row to `contracts/CHANGE-REQUESTS.md` with the requirement ID, then continue against the current contract with a stub behind an interface in our `client` layer.

**E. Self-review before commit**
> Review the diff against the Definition of done in AGENTS.md, the non-negotiables in the root CLAUDE.md, and the scope rules in developer-guide.md §6. Run `scripts/check-scope.sh`. List the gaps; don't fix them yet.

---

## 10. Anti-patterns and troubleshooting

| Symptom | Fix |
|---|---|
| The agent edited another service | `git restore` those files, remind it of the scope guard, and log a change request if the change was really needed. The hook blocks the push anyway. |
| The hook says "service branch changes contracts/…" | Move that change to a `contracts/<pkg>/CC-…` branch (§6.1); `git restore --source=origin/main contracts/<pkg>` on the service branch. |
| The hook rejects the branch name `worktree-…` | `git branch -m <service>/<REQ-ID>-name`. |
| The ledger conflicts on rebase | Keep both sections; renumber the later CC if numbers collide (§7). |
| A consumer quietly breaks after a merge | Somebody changed a contract without a CC, or a BREAKING change wasn't versioned. Revert it, then redo it through §6.1. |
| Docker runs out of memory | Fewer concurrent Testcontainers runs; one shared infra stack; stop services you aren't testing. |
| The agent loses the thread in a long session | `/clear` and restart with template A. |
| You need a deliberate cross-cutting change (root files) | A dedicated branch, `SCOPE_CHECK_SKIP=1 git push`, and the reason stated in the MR. |

Optional: if this workflow becomes binding, add a `DECISIONS.md` entry (next D-number) that references this guide, the way D-34 references the team guide.
