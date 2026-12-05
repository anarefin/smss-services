# smss-chassis – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

A versioned library API (no HTTP). Publish its public Java API and, for smss-loan-math, the golden test vectors as JSON.

Published (CC-001): artifact `com.smss:smss-chassis` 0.1.0; capabilities, entry points and stability levels in `../../contracts/smss-chassis/public-api.md`; signature baseline `../../contracts/smss-chassis/public-api.txt`; changes and upgrade notes in `CHANGELOG.md`.

## Events this package publishes

None in the §18.4 catalogue. Schemas it owns and that services publish through it (`../../contracts/smss-chassis/events/`): the §18.3 envelope (`EventEnvelope.json`, D-30), `exception.Raised` / `exception.Resolved` (D-04), `platform.UsageReported` (D-23).

## Events this package consumes

None in the §18.4 catalogue.

## Synchronous dependencies (calls out)

- None.
