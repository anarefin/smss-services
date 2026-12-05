# 03: problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats

**Requirements:** None in SPEC.md (§18.1 shared core)

**What to build:** A base error handler a service extends so every error leaves as RFC 9457 application/problem+json with a stable code, a message in the caller's language and the rule key when a rule blocked the request. Helpers give every list endpoint cursor pagination (default 50, max 500), every update optimistic concurrency with If-Match, and every payload money as two-decimal strings and dates/timestamps in ISO-8601 with offset.

**Blocked by:** #01 First published chassis artifact (0.1.0) with the public API surface and contract registry skeleton

**Status:** ready-for-agent

- [x] Errors are problem+json with a stable code (catalogue includes SOD_VIOLATION, RULE_BLOCKED, INVALID_TRANSITION, PERIOD_CLOSED, IDEMPOTENCY_CONFLICT, VERSION_CONFLICT) and the message in English or Kiswahili per caller.
- [x] When a rule blocks a request, the problem carries the rule key and version.
- [x] Error bodies never contain stack traces, SQL or schema names.
- [x] Cursor pagination rejects limit above 500 and has no unbounded mode.
- [x] An update with a stale If-Match version is rejected with a stable code.
- [x] Money serialises as strings with two decimals and dates as ISO-8601.
