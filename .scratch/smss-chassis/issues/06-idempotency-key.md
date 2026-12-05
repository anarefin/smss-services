# 06: Idempotency-Key store and replay for state-changing POST/PATCH

**Requirements:** None in SPEC.md (§18.1 shared core)

**What to build:** A filter a service switches on for every state-changing POST or PATCH: the Idempotency-Key header (UUID) is required, key + request hash + response are stored for 7 days, a replay returns the stored response, and the same key with a different body returns 409 IDEMPOTENCY_CONFLICT as problem+json.

**Blocked by:** #02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); #03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats

**Status:** ready-for-agent

- [ ] A state-changing request without an Idempotency-Key is rejected with a stable problem code.
- [ ] A replay with the same key and body returns the original status and body without running the handler again.
- [ ] The same key with a different body returns 409 IDEMPOTENCY_CONFLICT.
- [ ] Keys are scoped per MFI; the store table has mfi_id NOT NULL, RLS and an RLS test.
- [ ] Stored keys expire after 7 days [Default], configurable.
- [ ] Concurrent requests with the same key run the handler once.
