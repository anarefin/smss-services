# Issue tracker: Local Markdown

Issues for this repo live as markdown files inside each package's own directory (`<pkg-dir>` from the root `CLAUDE.md` table, for example `services/aml`, `libs/smss-chassis`, `apps/dfa-android`, `tests/e2e`, `deploy`). Cross-package files stay in `.scratch/`.

## Conventions

- One folder per package: `<pkg-dir>/issues/`
- Implementation issues are one file per ticket at `<pkg-dir>/issues/<NN>-<slug>.md`, numbered from `01`. Never put several tickets in one combined file.
- `.scratch/INDEX.md` is the cross-package ticket index: one table per package with blockers and depth, plus the starting frontier. Update it whenever you add a ticket or change its blockers.
- `.scratch/DECISIONS-PROPOSED.md` holds the proposed choices (G1–G8) the tickets rely on. `.scratch/OPEN-QUESTIONS.md` holds the questions still open. Binding decisions stay in the root `DECISIONS.md`.
- Ticket header lines, in this format:
  - `**Requirements:** <SPEC.md requirement IDs and D-NN decisions>`
  - `**Blocked by:** #NN, <package>#NN` (`None (can start immediately)` when nothing blocks it). A blocker in the same package is written `#NN`; one in another package is `<package>#NN`.
  - `**Status:** <role>` (role strings are in `triage-labels.md`)
- Acceptance criteria are a `- [ ]` checklist in the ticket body.
- Comments and conversation history go at the bottom of the file under a `## Comments` heading.

## When a skill says "publish to the issue tracker"

Create a new file under `<pkg-dir>/issues/` with the next free number, creating the directory if needed, and add its row to `.scratch/INDEX.md`.

## When a skill says "fetch the relevant ticket"

Read the file at the referenced path. The user normally passes the path or a reference such as `aml#03`, which means `<pkg-dir>/issues/03-*.md` for that package (here `services/aml/issues/03-*.md`).

## Wayfinding operations

Used by `/wayfinder`. The **map** is a file with one **child** file per ticket.

- **Map**: `.scratch/<effort>/map.md`, holding the Notes / Decisions-so-far / Fog body.
- **Child ticket**: `.scratch/<effort>/issues/NN-<slug>.md`, numbered from `01`, with the question in the body. A `**Type:**` line records the ticket type (`research`/`prototype`/`grilling`/`task`), and a `**Status:**` line records `claimed`/`resolved`.
- **Blocking**: a `**Blocked by:** #NN, #NN` line near the top. A ticket is unblocked when every ticket it lists is `resolved`.
- **Frontier**: scan `.scratch/<effort>/issues/` for tickets that are open, unblocked and unclaimed. The lowest number wins.
- **Claim**: set `**Status:** claimed` and save before doing any work.
- **Resolve**: append the answer under an `## Answer` heading, set `**Status:** resolved`, then add a context pointer (gist + link) to the Decisions-so-far section of `map.md`.
