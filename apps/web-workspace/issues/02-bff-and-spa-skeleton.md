# 02: BFF and SPA skeleton: sign-in, role-aware shell, bilingual formats

**Requirements:** NFR-USE-001, NFR-USE-004

**What to build:** A staff user opens the workspace, signs in through Keycloak (auth code + PKCE, with MFA where their role requires it) and lands in a shell. The navigation shows only the areas their roles and scope allow, in Kiswahili or English as they choose. The BFF keeps tokens on the server side and gives the browser a session cookie. It holds no business data, passes calls to service APIs through APISIX, adds an `Idempotency-Key` to every state-changing request, and shows problem+json errors as localised messages. The BFF runs on smss-chassis in Compose with health, readiness and metrics.

**Blocked by:** #01 Publish the BFF contract for the SPA and test clients; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); smss-chassis#03 problem+json errors (RFC 9457) and API conventions: cursor pagination, If-Match, money and date formats; smss-chassis#06 Idempotency-Key store and replay for state-changing POST/PATCH

**Status:** ready-for-agent

- [ ] Sign-in uses OIDC auth code + PKCE; tokens never reach browser storage; the session follows the token lifetimes from institution-iam (5 min access, 30 min idle, 10 h absolute [Default]) as configuration.
- [ ] Navigation is built from token roles and scope according to the §3.2 permission matrix. Hiding an action is only for convenience: a test shows that a forced call returns the service's 403 and the SPA shows its localised message (FR-SHR-004: scope is never enforced by the UI alone).
- [ ] Every state-changing request from the SPA carries an `Idempotency-Key` created once per user action and reused on retry; a replay shows the stored result; `409 IDEMPOTENCY_CONFLICT` is shown as a localised message.
- [ ] Updates send `If-Match` with the record version; a version conflict asks the user to reload.
- [ ] NFR-USE-001: full Kiswahili and English UI switchable per user; a test fails on any untranslated key.
- [ ] NFR-USE-004: dates DD/MM/YYYY, amounts with thousand separators and "TZS", times in EAT. Money is held as two-decimal strings from the APIs and never converted to floating point.
- [ ] BFF exposes health, readiness and metrics, with the OpenTelemetry trace ID on every log line; it is in the Compose stack behind APISIX.
- [ ] Cross-MFI isolation: every BFF endpoint is in the §24.3 suite; with MFI A's session, MFI B's IDs return 404.
- [ ] Coverage at least 90% lines on the BFF service package.
