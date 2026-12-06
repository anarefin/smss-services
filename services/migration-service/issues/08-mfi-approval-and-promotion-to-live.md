# 08: MFI approval and promotion from staging to live through owners' import APIs

**Requirements:** FR-MIG-003

**What to build:** Once a batch's validation is clean, the MFI approves it and migration-service promotes staging to live only through the owners' bulk-import APIs (D-18): branches, centres and staff to institution-iam; members, groups, memberships and guarantors to customer-origination; loans (history or balance mode), collateral and liabilities to loan-servicing; opening TB and bank accounts to finance. Each import runs as dry-run first, then commit.

**Blocked by:** #07 Rebuilding unreliable books – evidenced adjustments with independent review above materiality; customer-origination#01 Publish the customer-origination contract; finance#01 Publish the finance contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Given a batch with any unexplained difference or certification block, when promotion is requested, then it is refused with problem+json and a stable code.
- [ ] Given a clean batch without MFI approval, then promotion is refused; approval is recorded with actor and time and audited.
- [ ] Promotion calls POST /imports/{entity}?mode=dry-run for every entity in dependency order, and only if every dry-run passes calls mode=commit; each call carries an `Idempotency-Key` and a client-credentials JWT.
- [ ] A failed commit stops further entities, is recorded, and raises exception.Raised; retrying with the same idempotency keys does not duplicate imported records.
- [ ] Nothing is written to another service's schema directly (tested by contract stubs only).
- [ ] Tests are named after FR-MIG-003; ≥ 90 % line coverage on the service package.
