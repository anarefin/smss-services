# How `/implement-spec` runs in this repo

A developer runs `/implement-spec` (from `mattpocock/skills`) inside a service directory to build that service's tickets. The skill is generic. This file says how each of its steps works here, and **overrides the skill where the two differ**. It applies to Claude Code and Codex alike. Where a step uses subagents, an agent without subagents does the same work one ticket at a time.

You orchestrate. The developer answers questions, reviews the result and pushes. Keep messages to them short.

## Rules for the whole run
- **One service.** In a service run, edit only:
  - the service's directory, including its tickets in `<pkg-dir>/issues/` but not `<pkg-dir>/contracts/` or `CONTRACTS.md`;
  - its own `- [ ] <service>:` lines in `CONTRACT-CHANGES.md`;
  - new rows in `contracts/CHANGE-REQUESTS.md` with this service as *Requested by*. Never edit an existing row.

  A contract run edits a different set; see *Contract mode*. `scripts/check-scope.sh` and the pre-push hook reject anything else.
- Never edit `.scratch/INDEX.md`, another package's files or tickets, the root `CLAUDE.md`, `settings.gradle.kts`, `deploy/docker-compose.yml` or `DECISIONS.md`.
- **Precedence:** `DECISIONS.md`, then `<service-dir>/SPEC.md`, then `SHARED-CORE.md`. Also follow `<service-dir>/CLAUDE.md`, its `AGENTS.md`, and the root `CLAUDE.md` non-negotiables.
- **Missing contract piece:** add a row to `contracts/CHANGE-REQUESTS.md`, put a stub behind an interface in the `client` layer, and carry on. Never invent an endpoint, event or field, and never change another package.
- **Ambiguous requirement or regulatory value:** stop and ask the developer.
- **Commit messages** start with the requirement IDs (`FR-FIN-011: …`), or with the CC ID when adopting a contract change (`CC-004 FR-FIN-020: …`).
- **Never** push, open a PR or MR, merge into `main` or change git config. The developer opens the GitLab MR.

## Skill step 1: the spec and its tickets
1. **Service:**
   - use the skill argument if it names one: a service name, a directory or a `SPEC.md` path;
   - otherwise use the package whose directory contains the current working directory;
   - if neither gives a service, ask.
2. **Spec:** `<service-dir>/SPEC.md`.
3. **Tickets:** `<pkg-dir>/issues/NN-*.md`. Blockers are in each ticket's `**Blocked by:**` line and in `.scratch/INDEX.md`.
4. **Ticket scope.** Run `scripts/service-status.sh <service>` from the repo root.
   - The tickets in scope for this run are **all READY tickets**: every cross-package blocker is done on `origin/main`, and same-service blockers count as satisfiable inside the run.
   - BLOCKED tickets are **out of scope**. Don't start them; list them in the final report.
   - If ticket **#01 (publish the contract) is open**, the run is a contract run: #01 only. See *Contract mode*.
5. Check `.scratch/OPEN-QUESTIONS.md` for open items about this service, and name any that affect a READY ticket.
6. **Confirm once.** Show the developer:
   - contract or service mode;
   - pending CCs;
   - the READY tickets, in order;
   - the BLOCKED tickets, with what they wait for.

   Then ask "Build these?" Accept a narrower list if they give one.
7. If nothing is READY and no CC is pending, say so and stop.

## Skill step 2: exploration (optional)
Keep the exploration notes outside the repo, for example in the session scratchpad. Never commit them.

## Skill step 3: the integration branch
- **Branch:** run `scripts/start-service.sh <service>` instead of creating a branch yourself. It creates `contracts/<service>/CC-NNN-publish-<service>` in contract mode, otherwise `<service>/<REQ-ID>-<slug>` from `origin/main`. On an existing branch of this service, it keeps that branch.
- **If it refuses** (dirty tree, or another service's branch), show its message and stop.
- **No draft PR.** The repo is on GitLab and the developer opens the MR.

## Before skill step 4: adopt pending contract changes
For each CC that `service-status.sh` lists, oldest first:
1. Read its section in `CONTRACT-CHANGES.md` and the changed files under `<pkg-dir>/contracts/`.
2. Set this service's line to `IN-PROGRESS — <branch>`.
3. Write the tests first, then implement inside the service directory only.
4. Run the service's tests.
5. Commit (`CC-NNN <REQ>: …`), then set the line to `DONE — <commit>`. If the change doesn't affect this service, set `N/A — <reason>` instead.

Change no other ledger line.

## Skill steps 4–6: implementers and mergers
- **Concurrency cap.** Run at most 2 implementer subagents at a time for services that use Testcontainers. Run at most 3 for `smss-chassis`, `smss-loan-math`, `platform-compose`, `web-workspace` and `dfa-mobile`. Start more as the frontier opens.
- **Implementer brief.** Pass pointers, not copied text: the ticket path, the service `CLAUDE.md`/`AGENTS.md`, this file's rules, and the integration branch name.
- **Testing.** Implementers use the `tdd` skill, with one test per acceptance criterion named after the requirement ID. Each runs **only its own ticket's tests**, for example `./gradlew :services:<name>:test --tests '*FR_FIN_011*'`. The full build runs once at the end.
- **Closing a ticket.** In its own file, set `**Status:** done` and tick its acceptance boxes. Leave a box unticked, and say why, if you couldn't meet it.
- **Out-of-scope dependency.** If a ticket turns out to need another package's unmerged work, drop it, leave it open, and record why for the final report.

## Skill step 7: code review
1. Run the `code-review` skill on `git diff origin/main...HEAD`.
2. Also check the diff against:
   - the service `AGENTS.md` Definition of done;
   - the root non-negotiables;
   - every closed ticket's acceptance boxes. Each box needs a real test named after its requirement ID.
3. **Look hardest at:** money, tenancy/RLS (an RLS test for every new table), entity plus outbox in one transaction, idempotency, and state machines.
4. Fix everything in one implementer pass.

## Skill steps 8–9: close and clean up
1. Make sure the closed tickets' files say `**Status:** done`, and remove every implementer worktree.
2. Run `scripts/finish-service.sh`. It runs the full build once, the scope check, the ticket status check and the worktree check, then prints an MR description. Fix any failure and rerun it.
3. **Final report to the developer:**
   - tickets closed;
   - tickets blocked or dropped, and why;
   - CCs adopted;
   - change requests raised;
   - the printed MR description.
4. Tell the developer: "Review, then `git push -u origin HEAD` and open the MR. After it merges, run `/implement-spec` again for the remaining tickets."

## Contract mode (ticket #01 open)
The branch is `contracts/<service>/CC-NNN-publish-<service>`. Implement **ticket #01 only**, with one implementer and no fan-out.
- **Edit only:**
  - `<pkg-dir>/contracts/`;
  - `<service-dir>/CONTRACTS.md`;
  - `contracts/CONTRACTS-INDEX.md`;
  - `CONTRACT-CHANGES.md`: a summary row and a `### CC-NNN` section copied from the CC-000 format, with one `PENDING` line per consumer. Take the consumers from `CONTRACTS-INDEX.md` and the ticket. Don't change any other existing line;
  - `contracts/CHANGE-REQUESTS.md`: only the *Status* (`RESOLVED: CC-NNN`) and *MR* cells of rows whose *Owner* is this service, for the requests this CC answers;
  - `<pkg-dir>/issues/`.
- Write no service code.
- Close #01, commit, and run `scripts/finish-service.sh`.
- Tell the developer: "Push this branch and merge the contract MR, then run `/implement-spec` again for the service tickets." Then stop.
