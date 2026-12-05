# 02: Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant)

**Requirements:** FR-PLT-010, FR-PLT-011, FR-PLT-012 (shared core, implemented by smss-chassis)

**What to build:** A service using the chassis gets the tenant from the caller's token, resolves its placement through the tenant directory (cached, 60-second TTL, invalidated on change), and every database connection – JPA or JdbcTemplate – sets the tenant setting before any query. Migration helpers add mfi_id, the RLS policy and FORCE ROW LEVEL SECURITY to a table, and an RLS test harness lets every service prove isolation for each of its tables on real PostgreSQL.

**Blocked by:** #01 First published chassis artifact (0.1.0) with the public API surface and contract registry skeleton

**Status:** ready-for-agent

- [x] Test FR-PLT-010: the tenant is read from the token only; a mfi_id in path or body that differs from the token is rejected.
- [x] Every connection handed to JPA or JdbcTemplate has the tenant setting applied before the first statement and cleared when returned to the pool (D-28).
- [x] Directory lookups are cached for 60 seconds [Default] and invalidated on change; the lookup source is pluggable so it can be bound to the institution-iam tenant directory contract.
- [x] Test FR-PLT-011: the migration helper creates mfi_id NOT NULL, the policy on the tenant setting and FORCE ROW LEVEL SECURITY; the service role has no BYPASSRLS.
- [x] Test FR-PLT-012: a query with no tenant context returns zero rows and no error text that reveals schema names.
- [x] The RLS test harness runs against Testcontainers PostgreSQL with RLS on and fails for a table without a policy.
- [x] Works for tenancy levels 1, 2 and 3 with the same service code.
- [x] Coverage ≥ 90 % lines on the library's service logic.
- [x] Decision (proposed, see DECISIONS-PROPOSED.md G1): tables that hold no single MFI's data are declared platform-wide in a chassis global-table registry; they have no mfi_id, an RLS policy allowing read to every tenant role and write only to the owning service's platform role.
- [x] A build-time test fails any table that is neither tenant-scoped (mfi_id NOT NULL + RLS + FORCE) nor listed in the global-table registry.
