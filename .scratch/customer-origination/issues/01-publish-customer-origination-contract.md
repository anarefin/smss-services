# 01: Publish the customer-origination contract

**Requirements:** None (contract-first gate for all FR-MEM / FR-ORG tickets; D-01, D-02, D-09, D-10, D-12, D-18)

**What to build:** Consumers (web-workspace, dfa-mobile via collections, loan-servicing, finance, collections, aml, notifications, payment-tracker, compliance-reporting, migration-service, audit) can code against a merged, linted contract for customer-origination before any implementation exists. The full OpenAPI 3.1 for every provided endpoint, one JSON Schema per published event in the shared envelope, and the reporting view column list are published through a contract-change branch flow with a ledger entry per consumer.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI 3.1 published for the base path `/api/customer-origination/v1` covering every key endpoint in CONTRACTS.md (members, NIDA verify, consents, groups, group members, products, product versions, applications and the :submit / :recommend / :approve / :refuse commands, CRB enquiries, KFS / agreement generate and document sign, payout:release) plus the endpoints derived from SPEC.md (withdraw, return, start appraisal, cancel, expire visibility, guarantors, application documents, appraisal record, product activation, approval matrix, price schedule, eligibility result, education sessions, member changes)
- [ ] Decision-added endpoints included: record death with certificate (D-10) and bulk import of members, groups, memberships and guarantors with dry-run and commit modes (D-18)
- [ ] Every state-changing POST/PATCH declares a required Idempotency-Key header; every error response is RFC 9457 problem+json with a documented stable code per failure (e.g. guard failures of each §16.1 transition)
- [ ] Event JSON Schemas in the §18.3 envelope for customer.MemberRegistered, MemberUpdated, MemberReady, GroupChanged, MemberDeceased, ProductVersionApproved, origination.ApplicationReceived, ApplicationRefused, LoanApproved, PayoutConfirmed (payload includes beneficiary name and MSISDN/account per D-02)
- [ ] MemberUpdated schema carries only non-sensitive changed fields (no NIDA number or phone in clear)
- [ ] Reporting view published with a stable column list for members, groups, products/versions, applications, decisions and payouts (D-09)
- [ ] Contract change raised in a contract-change branch with one PENDING ledger line per consumer named in CONTRACTS.md and CONTRACTS-INDEX.md updated
- [ ] OpenAPI lint passes in the build
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
