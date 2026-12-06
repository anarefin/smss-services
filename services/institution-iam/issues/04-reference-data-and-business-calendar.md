# 04: Platform reference data, holiday calendar and working-day roll

**Requirements:** FR-PLT-014, FR-INS-020, FR-INS-021

**What to build:** (FR-PLT-014 is assigned to institution-iam by SHARED-CORE although not in SPEC.md.) SSE maintains platform-wide reference data (regions, districts, wards, banks, mobile money operators, ISIC sectors, currency) and the Tanzanian holiday calendar (gazetted public holidays for Mainland and Zanzibar). Each MFI adds branch-level closures. Services ask whether a date is a working day for a branch and what a due date rolls to under a product's convention (next, previous or none), without the instalment amount ever changing.

**Blocked by:** #02 Service skeleton on smss-chassis with tenant context, RLS baseline, outbox/inbox and health in Compose

**Status:** ready-for-agent

- [ ] FR-PLT-014: reference data is readable by every tenant and writable only by SSE users; an MFI user's write is refused with a stable problem+json code
- [ ] FR-INS-020: public holidays are held separately for Mainland and Zanzibar and editable only by SSE; an MFI can add closures for its own branches only (RLS test on branch closures)
- [ ] FR-INS-021: a due date on a non-working day rolls to the next working day by default; the product convention (next, previous, none) is passed in and honoured
- [ ] FR-INS-021: the roll returns a date only; the contractual instalment amount is never part of or changed by the calculation
- [ ] Roll calculation has 100 % branch coverage with golden vectors (weekend, consecutive holidays, Zanzibar-only holiday, branch closure)
- [ ] Reference data tables are registered global tables (G1) owned by institution-iam; other services read them through institution-iam's API or cached events, never its schema.
