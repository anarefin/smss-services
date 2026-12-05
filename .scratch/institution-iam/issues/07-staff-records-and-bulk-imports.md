# 07: Staff records, Keycloak user link and bulk imports of branches, centres and staff

**Requirements:** FR-INS-010

**What to build:** An MFI admin records staff (name, NIDA number, nationality, role, branch, start and end date) and links each to a Keycloak user in the MFI's organisation. Adding a non-Tanzanian needs a BoT approval reference, and a sixth active non-Tanzanian is blocked without an additional authorisation reference. migration-service promotes branches, centres and staff through the bulk import endpoint in dry-run (validation report only) or commit mode (D-18). Staff national IDs are the link data other services use for segregation of duties (FR-SHR-001).

**Blocked by:** #05 Keycloak realm, MFI organisations, token claims and password policy; #06 MFI profile and organisation tree (regions, branches, centres); rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] FR-INS-010: staff record holds name, NIDA number, nationality, role, branch, start and end date and the linked Keycloak user
- [ ] FR-INS-010: adding a non-Tanzanian without a BoT approval reference is refused with a stable problem+json code
- [ ] FR-INS-010: with five active non-Tanzanians, adding a sixth is refused unless an additional authorisation reference is recorded; the limit comes from the rule engine (BR-INS-003) with key and version recorded
- [ ] Accounts linked to the same NIDA number are identifiable so maker-checker can block them (FR-SHR-001)
- [ ] Bulk import (branches, centres, staff) in dry-run returns a per-row validation report and writes nothing; commit applies the same rules as single-record APIs and is idempotent on its Idempotency-Key (D-18)
- [ ] Committed centre imports emit institution.CentreChanged through the outbox in the same transaction
- [ ] RLS test on staff and user-link tables; NIDA number stored with chassis field encryption/masking
