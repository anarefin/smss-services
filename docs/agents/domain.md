# Domain Docs

How the engineering skills should use this repo's domain documentation when they explore the codebase. The layout is single-context.

## Before exploring, read these

- **`GLOSSARY.md`** at the repo root, if it exists.
- **`DECISIONS.md`** at the repo root. This is the binding decision log (D-NN IDs) and wins on conflict, ahead of the package `SPEC.md` and `SHARED-CORE.md`. It is large, so search it by decision or requirement ID instead of reading it whole.
- **`docs/adr/`**, if it exists: read the ADRs that touch the area you're about to work in.

If `GLOSSARY.md` or `docs/adr/` doesn't exist, **proceed silently**. Don't flag that it's missing, and don't suggest creating it upfront. The `/domain-modeling` skill creates these files lazily, once terms or decisions actually get resolved. Record new binding decisions as D-NN entries in `DECISIONS.md` (by MR), and use `docs/adr/` only for decisions that don't belong there.

## File structure

```
/
├── GLOSSARY.md
├── DECISIONS.md          ← binding D-NN decisions
├── SHARED-CORE.md
├── docs/adr/             ← optional, lazily created
├── services/<name>/SPEC.md
└── libs/, apps/, tests/
```

## Use the glossary's vocabulary

When your output names a domain concept (in an issue title, a refactor proposal, a hypothesis or a test name), use the term as `GLOSSARY.md` defines it, falling back to the SRS / `SHARED-CORE.md` wording. Don't drift to synonyms the glossary explicitly avoids.

If the concept you need isn't in the glossary yet, that's a signal. Either you're inventing language the project doesn't use (reconsider), or there's a real gap (note it for `/domain-modeling`).

## Flag decision conflicts

If your output contradicts a D-NN decision or an ADR, say so explicitly instead of silently overriding it:

> _Contradicts D-30 (Debezium CDC publishes), but worth reopening because…_
