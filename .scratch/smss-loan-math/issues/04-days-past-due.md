# 04: Days past due (DPD) with unpaid tolerance

**Requirements:** §15.4

**What to build:** loan-servicing, collections, migration-service (DPD comparison) and the DFA ask the library for a loan's DPD as of a date, given its instalments and what remains unpaid on each after all same-day receipts. Released as a minor version with DPD vectors in the bundle.

**Blocked by:** #01 Published versioned artifact – public calculation API surface, money/rounding conventions and golden-vector bundle format

**Status:** ready-for-agent

- [ ] DPD = max(0, as-of date − due date of the oldest instalment with unpaid amount > τ).
- [ ] τ (unpaid tolerance) is a caller-supplied parameter, default TZS 0 **[Default]**, accepted up to TZS 1,000; a value above 1,000 is rejected with a stable error.
- [ ] Given an instalment with unpaid residue ≤ τ, when DPD is computed, then that instalment is ignored and the next oldest unpaid instalment drives DPD.
- [ ] Given all instalments paid (or within τ), then DPD = 0.
- [ ] The calculation assumes end-of-day semantics (all same-day receipts already applied); this is stated in the API documentation.
- [ ] Group-loan rule BR-LSV-004 is not applied inside this function; the documentation states that loan-servicing applies it on top.
- [ ] Golden vectors (e.g. TV-DPD-*) covering τ = 0, τ = 1,000 with a rounding residue, multiple overdue instalments and an as-of date before the due date are added to the JSON bundle.
- [ ] 100 % branch coverage on this capability.
