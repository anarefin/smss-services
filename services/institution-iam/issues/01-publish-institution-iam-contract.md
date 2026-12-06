# 01: Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Requirements:** None directly (contract that every later ticket and every consumer codes against)

**What to build:** In a `contracts/institution-iam/CC-NNN-...` contract branch, publish the full OpenAPI 3.1 description of every institution-iam endpoint under the `/api/institution-iam/v1` base path, one JSON Schema per published event using the §18.3 envelope, and the reporting view column list. Consumers (finance, collections, customer-origination, loan-servicing, migration-service, web-workspace, dfa-mobile, every service that raises approval tasks) can then build against stubs before any institution-iam code exists. The branch adds the CONTRACTS-INDEX rows and a ledger section with one PENDING line per consumer, and merges to main before any implementation ticket.

**Blocked by:** None (can start immediately)

**Status:** done

- [x] OpenAPI covers the §18.2 key endpoint: branch-day open, close and provisional-close for a date
- [x] OpenAPI covers the decision additions: bulk import of branches, centres and staff with dry-run and commit modes (D-18); device enrolment codes, device register and device block (D-11); approval tasks create, inbox and decide (D-24); portfolio transfer start and owner acknowledgement (D-22)
- [x] OpenAPI covers the endpoints derived from SPEC: MFI register import and lookup, admission, tenant directory lookup (status and placement per mfi_id), MFI profile, regions/branches/centres, staff, governance register, lending policy register, BoT submissions, holiday calendar and working-day roll, branch-day reopen, onboarding stage progress, suspension/take-over/exit, access review report, monthly usage statement
- [x] Every state-changing POST/PATCH declares a required `Idempotency-Key` header and RFC 9457 problem+json error responses with stable codes (including FINANCIAL_EXCEPTION_OPEN)
- [x] Event JSON Schemas published for institution.BranchDayOpened, BranchDayClosed, BranchDayProvisionallyClosed, DeviceEnrolled, DeviceBlocked, CentreChanged, PortfolioTransferred, TaskDecided, each in the §18.3 envelope with the key payload from CONTRACTS.md
- [x] Reporting view published with a stable column list for the institution tables (D-09)
- [x] mfi_id appears only as a platform-issued, read-only UUIDv7 in every schema (FR-PLT-004)
- [x] Contracts lint clean under the platform OpenAPI lint; ledger section lists one PENDING line per consumer named in CONTRACTS-INDEX (CC-003: 12 consumers)
- [x] Contract publishes institution.MfiStatusChanged (status active / suspended / under_management / read_only / exited, postingAllowed flag, effective time, reason code) and a directory read of current status (G3). Also publishes institution.TenantPlacementChanged and the directory list of placements (CR #1, CR #12).
- [x] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8). Note: the web-workspace#01 screen map is not published yet, so the list/search endpoints are derived from SPEC.md (one cursor-paginated list per register); further screen needs come by change request and a later CC.
