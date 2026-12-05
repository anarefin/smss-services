# 11: Onboarding suite: admit, configure, migrate in both modes, certify, go live

**Requirements:** §24.2 Onboarding

**What to build:** A scenario that admits a new MFI, configures it, migrates data in history mode and in balance mode through migration-service, certifies and goes live, and shows a customer-liability shortfall blocks certification.

**Blocked by:** #01 End-to-end harness: bring up the Compose stack, seed MFIs, drive provider-sim and simulated time; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); migration-service#01 Publish the migration-service contract (OpenAPI, events, reporting view)

**Status:** ready-for-agent

- [ ] MFI admitted and configured at a chosen tenancy level.
- [ ] Migration in history mode and in balance mode passes dry-run then commit.
- [ ] A liability shortfall blocks certification; after correction certification succeeds and the MFI goes live.
