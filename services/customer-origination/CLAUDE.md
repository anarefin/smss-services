# customer-origination – Claude Code instructions

This directory is the **customer-origination** package (Business service). In a session for this package, change only files under `services/customer-origination/`: its contracts live in `services/customer-origination/contracts/` and its tickets in `services/customer-origination/issues/`. Anything else goes through `contracts/CHANGE-REQUESTS.md` or an MR by its owner.

@AGENTS.md

## Files here – read on demand, don't load whole
- `SPEC.md` – verbatim SRS requirements. Search for the requirement ID you are working on (for example `FR-XXX-010`) and read that block and its acceptance criteria. Don't read the whole file unless asked.
- `CONTRACTS.md` – APIs and events you provide and consume, including the binding additions at the end. Read it before you change any controller, client, event or payload.
- `../../DECISIONS.md` – read the decision IDs that AGENTS.md lists for this package. A decision wins over SPEC.md.

## Commands
```bash
./gradlew :services:customer-origination:build                 # compile + unit + component tests, from the repo root
./gradlew :services:customer-origination:test --tests '*FR_XXX*'   # one requirement's tests
docker compose -f deploy/docker-compose.yml up -d --build customer-origination   # run this service alone (infra + stubs)
```
Commands assume the Gradle and Compose conventions set by platform-compose; if one is missing, say so instead of inventing a different layout.

## How to work a requirement
1. Plan first: restate the requirement and its acceptance criteria, list the files you will touch, and wait for approval.
2. Write the acceptance criteria as tests (Given / When / Then), then the code.
3. Run the build and tests above, then check the Definition of done in AGENTS.md.
4. Commit with the requirement IDs in the message (`FR-XXX-010: …`); never push to `main`.
