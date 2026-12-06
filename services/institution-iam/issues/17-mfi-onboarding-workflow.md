# 17: MfiOnboarding workflow with stage gates and compensation

**Requirements:** FR-SHR-032

**What to build:** Admitting an MFI starts the MfiOnboarding Temporal workflow (ID from the mfi_id) through the five stages Admit, Configure, Migrate, Certify and Go live, each with owner, checklist and gate; no gate can be skipped and the tenant directory status follows the stage. In Configure, simulator wallets, paybill, bank accounts including the segregated collateral account, credentials and SMS sender ID are generated automatically through integration-hub. A saga step that fails after earlier steps succeeded runs its compensations, or parks the workflow in the exception queue with full context when compensation is unsafe.

**Blocked by:** #03 MFI register import, admission check and tenant directory; #05 Keycloak realm, MFI organisations, token claims and password policy; #06 MFI profile and organisation tree (regions, branches, centres); integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events); migration-service#01 Publish the migration-service contract (OpenAPI, events, reporting view); smss-chassis#16 Temporal worker and workflow conventions (tenant-aware workers, deterministic IDs, activity idempotency)

**Status:** ready-for-agent

- [ ] Stage 1 gate: licence verified against the register, service agreement signed, provider type and jurisdiction set, tenancy level chosen
- [ ] Stage 2 gate: branches, centres, chart of accounts mapped, products with BoT fee approvals, approval limits, roles, users, payment accounts and credentials, segregated collateral account and SMS sender ID present; provider-generated items are created through integration-hub and carry provider_mode = SIMULATED
- [ ] Stage 3 gate: migration validation report clean or every exception dispositioned (from migration-service)
- [ ] Stage 5 gate: dress rehearsal passed, users trained, DFA devices enrolled, first branch day opened
- [ ] Attempting to advance past an unmet gate is refused with a stable problem+json code; tenant directory status moves admitted → configuring → migrating → certified → live with the stage
- [ ] FR-SHR-032: a failing step after earlier successes runs the defined compensations (e.g. remove generated simulator accounts); where money has moved it parks the workflow via exception.Raised with full context instead
- [ ] Starting onboarding twice for the same mfi_id is a no-op (deterministic workflow ID)
- [ ] Tests named after FR-SHR-032 and per-stage gate tests
