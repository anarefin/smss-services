# 01: Published versioned artifact – public calculation API surface, money/rounding conventions and golden-vector bundle format

**Requirements:** §15 (preamble: money and rate representation, rounding, shared versioned library, golden vectors)

**What to build:** Publish the first semantic version of the smss-loan-math library to the Compose Maven repository so loan-servicing, customer-origination, migration-service and finance can pin it and code against its public API before the calculations exist. The release fixes the public entry points for every §15 capability (schedule generation, daily accrual, back-dated recalculation, days past due, classification/provisioning/portfolio ratios, EAR, payoff quote, capital and liquidity), the money and rate conventions, and the language-neutral JSON golden-vector bundle format that the DFA Kotlin port consumes (D-17). Unimplemented entry points fail explicitly rather than return values.

**Blocked by:** platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [ ] The library is published with a semantic version under the `com.smss:smss-loan-math` coordinates and can be declared by version (never as a project dependency) from a service build (D-16, D-17).
- [ ] The public API names one entry point per §15 capability (15.1–15.8) with inputs and outputs expressed in domain terms; the API is documented and its compatibility rules (semantic versioning, additive minor releases) are stated in the release notes.
- [ ] Money is represented as exact decimals (no binary floating point anywhere in the library), stored-precision NUMERIC(18,2) compatible, and every posted amount is rounded half-up to whole shillings; rates are annual decimals with 6 decimal places (NUMERIC(9,6)).
- [ ] Every regulatory or **[Default]** value (rounding unit, unpaid tolerance τ, classification bands, provision rates, materiality, etc.) is an input parameter supplied by the caller from the rule engine, never a constant inside the library; outputs echo the parameter values used so callers can record rule key and version.
- [ ] A JSON Schema for the golden-vector bundle is published with the artifact (vector ID such as TV-SCH-01, capability, inputs, expected outputs to the shilling, library version); the bundle is versioned together with the library and published as its own downloadable artifact for dfa-mobile.
- [ ] The bundle in this release carries TV-SCH-01 and TV-EAR-01 exactly as stated in §15.1 and §15.6 (inputs and expected outputs), even though the calculations land in later tickets.
- [ ] Build enforces 100 % branch coverage on calculation code and runs every golden vector in the bundle on every commit (D-32 (c), §24.1); the gate is wired now and passes on the stub surface.
