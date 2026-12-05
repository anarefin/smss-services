# Contract change requests

Raise a change here (and in an MR labelled `contract-change`) when a contract you consume is missing something or wrong. Never work around it locally. The owning package's developer answers by publishing a CC in the root `CONTRACT-CHANGES.md`, which tracks adoption by every consumer; if the change alters a decision, the architecture owner adds a new entry to `DECISIONS.md`.

| # | Date | Requested by (package) | Owner (package) | Contract (API / event) | Change needed | Why (req ID) | Status | MR |
|---|---|---|---|---|---|---|---|---|
| 1 | 2026-12-05 | smss-chassis | institution-iam | Tenant directory: placement lookup API + placement-changed event | A service-to-service lookup returning an MFI's tenancy level (1/2/3) and, per service, its dedicated schema (level 2) or database (level 3); and an event when a placement changes (FR-PLT-013 directory switch) so `CachingTenantDirectory.invalidate(mfiId)` can run. No such row exists in CONTRACTS-INDEX. Chassis 0.2.0 binds through the pluggable `TenantDirectory` interface meanwhile. | FR-PLT-010, FR-PLT-013 | OPEN | |
