# 17: MFI status cache and write guard (suspension, take-over, posting gate)

**Requirements:** FR-PLT-022, FR-PLT-030 (enforcement mechanism)

**What to build:** Every service must refuse the right writes for a suspended, read-only or not-yet-certified MFI without each one re-implementing it. The chassis keeps a per-MFI status cache fed by institution.MfiStatusChanged (directory API as cold-start fallback) and offers a guard services apply to state-changing endpoints and event handlers, rejecting with problem+json MFI_SUSPENDED, MFI_READ_ONLY or POSTING_NOT_ALLOWED.

**Blocked by:** #02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); #03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; #05 Inbox dedup for the POST /events consumer endpoint; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Given MFI A is suspended, when a guarded POST for A arrives, then it returns 409 problem+json MFI_SUSPENDED and nothing is written.
- [ ] Given postingAllowed=false, then guarded posting operations return POSTING_NOT_ALLOWED while reads still work.
- [ ] A status change applies within one event delivery; on cold start the cache loads from the directory API.
- [ ] Event handlers marked as guarded park (not drop) events for a blocked MFI and resume when allowed.
- [ ] Decision (proposed, see DECISIONS-PROPOSED.md G3): one enforcement point in the chassis; services opt endpoints in by category (origination, payout, posting).
