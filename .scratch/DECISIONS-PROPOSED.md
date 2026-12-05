# Proposed decisions from ticket breakdown (2026-12-05)

These were confirmed by the package owner during `/to-tickets` and are already written into the tickets (look for `G1`–`G8`). They change shared rules or contracts, so the architecture owner should turn them into `DECISIONS.md` entries and `CONTRACT-CHANGES.md` CCs by MR. Nothing outside `.scratch/` has been edited.

## Breakdown choices
- **Q1 Granularity:** keep about 14 tickets per package (338 total).
- **Q2 Cross-package blocking:** a ticket blocks only on other packages' contract tickets (#01) and on platform-compose, smss-chassis and smss-loan-math capability tickets. Services work against stubs (team guide §5). This applies to qa-e2e too.
- **Q3 Restructure:**
  - The INT-011 end-to-end proof moved from integration-hub (old #15, deleted) into qa-e2e#12.
  - New ticket smss-chassis#16, Temporal worker and workflow conventions. All workflow tickets block on it.
  - New ticket cdc-relay#09, row-level replication of reporting views into the reporting database. compliance-reporting#03 blocks on it.

## Gap decisions
| ID | Gap | Decision (industry practice) | Tickets touched | Needs |
|---|---|---|---|---|
| G1 | "Every table has mfi_id" vs platform-wide data | Tables explicitly declared platform-wide in a chassis global-table registry have no mfi_id. Every tenant can read them; only the owning service can write them. A test fails any table that is neither tenant-scoped nor registered. | smss-chassis#02, rule-engine#03, institution-iam#04, documents#05, sector-reports#03 | DECISIONS entry; root CLAUDE.md wording ("every table holding MFI data") |
| G2 | Nothing tells services a notice was delivered | notifications publishes NoticeDelivered and NoticeUndelivered, carrying the requester's correlationId and the provider's delivered-at time. | notifications#01/#04, customer-origination#18, collections#18 | CC on notifications |
| G3 | No way for services to learn MFI status | institution-iam publishes institution.MfiStatusChanged, which includes a postingAllowed flag. A chassis status cache and write guard enforce it, returning problem+json MFI_SUSPENDED / MFI_READ_ONLY / POSTING_NOT_ALLOWED. | institution-iam#01/#18/#19, new smss-chassis#17 | CC on institution-iam; DECISIONS entry |
| G4 | DFA sync covers only a few commands | collections is the single sync gateway. It defines a versioned command envelope and catalogue, and forwards commands it doesn't own to their owners' APIs with the same Idempotency-Key. | collections#01, new collections#20, dfa-mobile#01/#13 | CC on collections |
| G5 | Contract index mismatches | DECISIONS wins. `POST /aml/cases/{id}/str` belongs to aml (D-25). compliance-reporting publishes ReturnReady, ReturnSubmitted and FileRejected. RPT-R08 is only a listing, built from aml's aggregate reporting view. | aml#01, compliance-reporting#01/#16 | Corrections to CONTRACTS-INDEX and compliance CONTRACTS.md |
| G6 | Outbox cleanup would write to other services' schemas | Each service runs a chassis retention job that deletes only its own delivered outbox rows. The relay never deletes, and its archive is written from the event stream. | cdc-relay#06, smss-chassis#04 | DECISIONS entry (NFR-ARC-004 mechanism) |
| G7 | No penalty formula or allocation order in §15 | Pure, parameterised functions in smss-loan-math (new #08; back-dated recalculation renumbered to #09, capital/liquidity to #10). loan-servicing owns the rule values and the order. | smss-loan-math#08/#09, loan-servicing#04/#07, migration-service#05 | §15 note in DECISIONS |
| G8 | web-workspace SPEC is thin | The BFF only composes owner APIs. web-workspace#01 publishes a map of screens to endpoints. Each owner's #01 adds the cursor-paginated list/search endpoints those screens need. The screen list needs product-owner sign-off. | web-workspace#01, every service #01 | PO sign-off; CCs per owner |
