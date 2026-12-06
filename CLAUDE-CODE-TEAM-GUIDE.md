# Working on SMSS with Claude Code – team guide

This guide is for developers building SMSS with Claude Code in one GitLab monorepo. Each developer owns several packages and runs one Claude Code session per package, each in its own git worktree (D-33, D-34). Read it once, then keep the **Daily loop** section at hand.

---

## 1. How the instruction files fit together

| File | Where | Loaded by Claude Code | Purpose |
|---|---|---|---|
| `CLAUDE.md` | repo root | At launch in every session started anywhere in the repo | Shared rules: non-negotiables, code style, git/MR rules, package map |
| `<package>/CLAUDE.md` | each package directory | At launch if you start Claude in that directory; otherwise the first time Claude reads or edits a file there | Package scope guard, commands, how to work a requirement; imports `AGENTS.md` |
| `<package>/AGENTS.md` | each package directory | Through the `@AGENTS.md` import in the package `CLAUDE.md` | Scope, owned requirement IDs, boundaries, code structure, definition of done |
| `SPEC.md`, `CONTRACTS.md` | each package directory | Not loaded automatically: Claude reads them when needed | Verbatim requirements; APIs and events |
| `SHARED-CORE.md`, `DECISIONS.md`, `contracts/CONTRACTS-INDEX.md` | repo root | Not loaded automatically | Binding shared context; decisions override the SRS |
| `CLAUDE.local.md` | anywhere, gitignored | With the `CLAUDE.md` at the same level | Your personal preferences; never committed |

Why it's built this way:
- When a directory has a `CLAUDE.md`, Claude Code doesn't read `AGENTS.md` on its own, so each package `CLAUDE.md` imports it explicitly with `@AGENTS.md`.
- Anthropic recommends keeping each `CLAUDE.md` under about 200 lines, and imported files load in full. The big files (`SPEC.md`, `SHARED-CORE.md`, `DECISIONS.md`) are therefore referenced by path, never imported. Claude searches them by requirement ID.
- Files load from the root down to your working directory. Package instructions are read after the root ones, so they apply on top.

---

## 2. One-time setup (each developer)

1. Install Claude Code and sign in with your team account.
2. Clone the GitLab repo, then run `claude` once at the repo root to accept the workspace-trust prompt. Worktree sessions need this.
3. Install the toolchain that platform-compose defines: Java 25, Docker with Compose, and Node for the SPA. For the DFA, also Android Studio / SDK.
4. Put local secrets in `.env` (gitignored). `.worktreeinclude` already lists `.env` and `.env.local`, so Claude Code copies them into every worktree it creates.
5. Optional: add a personal `CLAUDE.local.md` for your own preferences, such as preferred test style, language or editor. It's gitignored and exists only in the checkout where you create it. To use the same notes in every worktree, keep them in your home directory and import them, for example `@~/.claude/smss-personal.md`.

Don't put team rules in `CLAUDE.local.md` or `~/.claude/CLAUDE.md`. Team rules go in the committed files, through an MR.

---

## 3. Who owns what

- Every package has exactly one **owner developer** and one **backup reviewer**. Record them in `.gitlab/CODEOWNERS` so GitLab asks the right people to approve:

```text
[Platform]
/deploy/                     @owner-platform
/libs/smss-chassis/          @owner-platform
/libs/smss-loan-math/        @owner-lending
/CLAUDE.md                   @architecture-owner
/DECISIONS.md                @architecture-owner
/SHARED-CORE.md              @architecture-owner

[Lending]
/services/customer-origination/   @dev-a
/services/loan-servicing/         @dev-a
/services/payment-tracker/        @dev-b

[Contracts]
/services/customer-origination/contracts/  @dev-a
/services/loan-servicing/contracts/        @dev-a
```

- Repo-wide files belong to platform-compose: `settings.gradle.kts`, `build-logic/`, `deploy/docker-compose.yml` and the version-catalog template. Other developers propose changes to them in small MRs and never edit them from a package session.
- `DECISIONS.md`, `SHARED-CORE.md` and the root `CLAUDE.md` belong to the architecture owner.

---

## 4. Parallel sessions: one package, one worktree, one branch

Each Claude Code session gets its own checkout, so sessions never overwrite each other.

**Option A – let Claude Code create the worktree (quickest)**

```bash
# from the main checkout
claude --worktree finance-fr-fin-010
```

This creates `.claude/worktrees/finance-fr-fin-010/` on a new branch `worktree-finance-fr-fin-010`, branched from `main` on the remote. Start your first prompt with the package:

> We are working on the finance package in `services/finance/`. Read `services/finance/CLAUDE.md` and then plan FR-FIN-010.

Reading that file loads the package instructions. Before pushing, rename the branch to the team convention:

```bash
git branch -m finance/FR-FIN-010-posting-rules
```

**Option B – create the worktree yourself (branch name from the start)**

```bash
git fetch origin
git worktree add ../smss-finance -b finance/FR-FIN-010-posting-rules origin/main
cd ../smss-finance/services/finance
claude          # loads root CLAUDE.md and services/finance/CLAUDE.md at launch
```

If you enable Claude Code's sandbox, start sessions at the worktree root rather than in a subdirectory. Otherwise git commits can fail with an `index.lock` error.

**Rules**
- One session per package at a time. If you own three packages, run up to three terminals, each in its own worktree.
- Never point two sessions at the same package on the same branch.
- To review or continue a colleague's MR: `claude --worktree "#123"` (or the MR URL) checks out that merge request in its own worktree.
- Clean up after merge. Claude Code offers to remove its worktrees when you exit; remove manual ones with `git worktree remove ../smss-finance`.

---

## 5. Order of work across the team

1. **Contracts first (week 1 for every package).** Each owner asks Claude to draft `<pkg-dir>/contracts/openapi.yaml`, the event JSON Schemas and `reporting-view.yaml` from `CONTRACTS.md` (including the decision additions). Each draft goes into one MR labelled `contract`, with the consuming packages' owners as reviewers. Nobody writes service code against an unmerged contract.
2. **Wave 0:** platform-compose (Gradle root, Compose stack, CI), smss-chassis and smss-loan-math publish their first versions.
3. **Waves 1–3** run in parallel against the merged contracts, using stubs for services that aren't ready yet. The waves only say when real integration can happen.
4. qa-e2e writes scenario suites from day one against the contracts and the provider-sim triggers.

---

## 6. Daily loop for one requirement

| Step | You do | Prompt example |
|---|---|---|
| 1 Sync | `git fetch && git rebase origin/main` in your worktree | — |
| 2 Plan | Turn on plan mode (Shift+Tab cycles the modes) | "Plan FR-LSV-021 (back-dated payment recalculation). Quote the requirement and its acceptance criteria from SPEC.md, list the decisions that apply, the files you will touch and the tests you will write. Don't edit anything yet." |
| 3 Review the plan | Check scope, layer placement and contracts. Correct it before approving. | "Move the recalculation into LoanRecalculationService; the controller must stay thin (D-31)." |
| 4 Tests first | Let Claude write the acceptance tests | "Write the Given/When/Then tests for FR-LSV-021 first and run them; they should fail." |
| 5 Implement | Approve edits in small steps | "Implement until the FR-LSV-021 tests pass. Use smss-loan-math for the interest recalculation." |
| 6 Verify | Run the package build | "Run `./gradlew :services:loan-servicing:build` and fix any failures." |
| 7 Self-review | Ask Claude to check its own diff | "Review the diff against the Definition of done in AGENTS.md and the non-negotiables in the root CLAUDE.md. List gaps; don't fix yet." |
| 8 Commit | Commit with requirement IDs | "Commit with message `FR-LSV-021: recalculate loan from value date`." |
| 9 MR | Push and open the MR with the template | — |
| 10 Reset | `/clear` before the next requirement | — |

Tips that keep sessions sharp:
- Name the requirement ID in every task. Claude then reads only that block of `SPEC.md`.
- Use `/clear` between requirements; a long session drifts.
- If Claude makes the same mistake twice, fix the instruction file rather than repeating yourself: propose a one-line change to the package `CLAUDE.md` in an MR.
- Ask Claude to explain a regulation-driven rule back to you before it codes it (for example the 14-day recovery notice, value dating or allocation order).

---

## 7. Merge requests and review

Add this as `.gitlab/merge_request_templates/Default.md`:

```markdown
## Package
<!-- e.g. loan-servicing -->

## Requirements
<!-- FR-/BR-/NFR- IDs and decision IDs this MR implements -->

## Checklist
- [ ] Only files in my package directory changed (contracts only in a contract branch)
- [ ] Every acceptance criterion has a passing automated test named after its ID
- [ ] New tables: mfi_id NOT NULL, RLS + FORCE RLS, RLS test
- [ ] State change and outbox row in one @Transactional service method
- [ ] No double/float in entity, dto or service code; money is BigDecimal
- [ ] Controllers thin; logic in @Service; entities not exposed
- [ ] Contracts unchanged, or a merged contract MR / change request is linked
- [ ] No hard-coded regulatory values (rule engine used, rule version stored)
- [ ] No secrets, .env or CLAUDE.local.md committed
- [ ] Claude self-review done against AGENTS.md Definition of done
```

- **Approvals:** CODEOWNERS approval is required. Code touching money, permissions or tenancy needs two approvals (SRS §21.4). Code review replaces automated layer checks (D-32).
- **Human review is mandatory.** Claude's output is a contributor's work and is reviewed like any other.
- **Optional: Claude in GitLab CI.** Claude Code has a GitLab CI/CD integration (beta, maintained by GitLab). It runs as a job in your own runners with a masked `ANTHROPIC_API_KEY` variable, or through Amazon Bedrock or Google Cloud. It can be triggered from MRs or by `@claude` mentions through a webhook listener, and it follows the repo's `CLAUDE.md`. Uses that fit here: a first-pass MR review against the checklist, or drafting fixes for a failing pipeline. Set `--max-turns` and a job `timeout` to control cost.

---

## 8. Changing specs, decisions and shared files

- `SPEC.md` files are verbatim SRS text. Don't edit them to match the code.
- When something must change, the architecture owner adds a new entry in `DECISIONS.md` (next free D-number) in an MR. Affected package `CONTRACTS.md` / `AGENTS.md` files are updated in the same MR.
- Contract changes between packages go through `contracts/CHANGE-REQUESTS.md` and an MR labelled `contract-change`. The owner implements them, and the consumers approve.
- Bumping a smss-chassis or smss-loan-math version is a per-service MR. Each service upgrades on its own schedule.

---

## 9. Do and don't

**Do**
- Start every session by naming the package and the requirement ID.
- Keep Claude in plan mode for anything touching money, tenancy, state machines or contracts.
- Let Claude run the tests and read the failures; paste CI logs into the session when a pipeline fails.
- Keep each MR to one requirement group so reviews stay short.

**Don't**
- Ask one session to work across packages, or "fix" another team's code in passing.
- Let Claude add Lombok, ArchUnit, Spring Modulith, jOOQ or `project(...)` dependencies on the libraries.
- Import `SPEC.md`, `SHARED-CORE.md` or `DECISIONS.md` into a `CLAUDE.md`. They are too large and would crowd out the working context.
- Approve "allow always" for commands that delete files, push, or call outside hosts.
- Commit `CLAUDE.local.md`, `.env` or credentials.

---

## 10. Troubleshooting

| Symptom | Fix |
|---|---|
| Claude ignores package rules | You started outside the package and Claude hasn't touched a file there yet. Tell it to read `<package>/CLAUDE.md`, or start the session in that directory. |
| Claude edits another package | Stop it, revert the edit, and remind it of the scope guard. If it happens repeatedly, tighten the first lines of the package `CLAUDE.md` in an MR. |
| `--worktree` fails with a trust error | Run `claude` once in the main checkout and accept the trust prompt. |
| `.env` missing in a worktree | Check `.worktreeinclude`, or copy the file in by hand for manual worktrees. |
| Two developers need the same contract change | One change-request row and one MR by the owner; both consumers review it. |

---

## Sources
- [How Claude remembers your project (CLAUDE.md, imports, AGENTS.md)](https://code.claude.com/docs/en/memory)
- [Run parallel sessions with worktrees](https://code.claude.com/docs/en/worktrees)
- [Claude Code GitLab CI/CD](https://code.claude.com/docs/en/gitlab-ci-cd)
- [Best practices](https://code.claude.com/docs/en/best-practices)
