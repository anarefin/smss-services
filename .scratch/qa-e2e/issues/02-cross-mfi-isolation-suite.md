# 02: Cross-MFI isolation suite (§24.3) as a blocking release gate

**Requirements:** §24.3, FR-PLT-015 (suite part; CI gate owned by platform-compose)

**What to build:** For two MFIs placed at each tenancy-level pair (1-1, 1-2, 1-3, 2-3), the suite reads every published OpenAPI contract and calls every endpoint with MFI B's IDs under MFI A's token, and checks reports, exports, CRB files, search, documents, audit search, DFA pull, webhooks with B's account on A's route and support access without approval. It also runs direct SQL as each service role with A's tenant setting.

**Blocked by:** #01 End-to-end harness: bring up the Compose stack, seed MFIs, drive provider-sim and simulated time

**Status:** ready-for-agent

- [ ] Every read endpoint with B's IDs under A's token returns 404.
- [ ] Every write returns 404 or 403 and changes nothing.
- [ ] List endpoints never return B's rows.
- [ ] Reports, exports, CRB files, search, documents, audit search, DFA pull, cross-routed webhooks and unapproved support access are covered.
- [ ] Direct SQL with a service role and A's tenant setting returns no B rows, for every service schema.
- [ ] Endpoint coverage is derived from the published contracts, so new endpoints are included automatically; an endpoint without a test case fails the suite.
- [ ] Any failure exits non-zero so the release gate blocks.
