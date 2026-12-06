# 20: MFI admin console: organisation, staff, users and portfolio transfer

**Requirements:** UI for FR-INS-001, FR-INS-002, FR-INS-003, FR-INS-004, FR-INS-010, FR-INS-011, FR-INS-012, FR-INS-013, FR-INS-020, FR-SHR-023, FR-SHR-024

**What to build:** The MFI admin maintains the institution profile and the region, branch and centre tree, staff records, the governance and lending-policy registers, and the business calendar. They manage users and roles, with a second admin approving changes. They start portfolio transfers between officers or branches (D-22) and run the quarterly access review. Deactivating staff revokes their sessions and DFA binding.

**Blocked by:** #04 Single task inbox with SLA, priority, delegation and decide; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Org tree editor follows institution-iam's rules (branch open, relocate and close only after its preconditions), with the server's refusals shown.
- [ ] User and role changes are maker-checker by a second admin; roles can be narrowed but never widened beyond the platform maximum.
- [ ] Portfolio transfer starts with an `Idempotency-Key` and shows each owner's acknowledgement state.
- [ ] Access review report is downloadable as an audited export.
