# 01: Publish the BFF contract for the SPA and test clients

**Requirements:** — (contract publication; web-workspace owns no requirement IDs)

**What to build:** web-workspace has no API or event in §18.2/§18.4, but its BFF is an HTTP surface used by its own SPA and by qa-e2e and the §24.3 isolation suite. This ticket publishes the BFF OpenAPI 3.1 contract (session, current user and permissions, navigation, the sensitive-view audit call, and the routing rules for passing domain API calls through to APISIX) through a `contracts/web-workspace/CC-NNN-...` branch. It also records, as consumer expectations, which owner endpoints each workspace area depends on. Endpoints the screens need that owners have not published become change requests, not local inventions.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI 3.1 for the BFF published under the web-workspace contracts area: session start, callback and end (OIDC auth code + PKCE handled by the BFF), current user (roles, scope, MFA level, language), sensitive-view audit, and pass-through routing to `/api/<service>/v1/...`.
- [ ] Pass-through rules are explicit: the tenant comes only from the token; any `mfi_id` in a path or body is never used for authorisation; `Idempotency-Key` and `If-Match` headers are passed through unchanged; problem+json errors are passed through with their stable codes.
- [ ] A consumer-expectation list maps each later ticket to the owner endpoints it uses (customer-origination, loan-servicing, collections, finance, compliance-reporting, aml, audit, exceptions-recon, institution-iam, rule-engine, documents, sector-reports, provider-sim).
- [ ] Gaps found while building the list are raised in the change-request register naming the owner, including: SSE support-access request and approval (FR-SHR-005), the supervisor receipt-rebuild screen data (FR-DFA-041), sector portal queries (FR-CMP-062), and list/search endpoints for work queues that §18.2 does not show.
- [ ] Merged via the CC branch flow with a `### CC-NNN` ledger section; qa-e2e listed as consumer (`PENDING`).
- [ ] Publishes a screen -> owner endpoint map; every missing list/search endpoint is raised as a change request to its owner, using chassis cursor pagination conventions (G8).
- [ ] Screen list needs product-owner sign-off before tickets 04-25 move to ready-for-agent (G8).
