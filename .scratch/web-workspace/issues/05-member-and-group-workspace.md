# 05: Member and group workspace

**Requirements:** UI for FR-MEM-001, FR-MEM-002, FR-MEM-003, FR-MEM-004, FR-MEM-005, FR-MEM-006, FR-MEM-007, FR-MEM-010, FR-MEM-011, FR-MEM-020, FR-MEM-021, FR-MEM-022, FR-MEM-023, D-10

**What to build:** Branch staff register and look up individual and business members. They run NIDA verification, see duplicate warnings and the AML due-diligence outcome, record consents, and follow the member status lifecycle. They also create groups, manage memberships and move groups through their lifecycle, and can record a member's death with a certificate under maker-checker. customer-origination owns all the data. The screens call its API and show its rule-cited refusals.

**Blocked by:** #02 BFF and SPA skeleton: sign-in, role-aware shell, bilingual formats; #04 Single task inbox with SLA, priority, delegation and decide; customer-origination#01 Publish the customer-origination contract

**Status:** ready-for-agent

- [ ] Member registration, edit (with version check) and status shown as in the customer-origination contract; actions offered according to the §3.2 matrix (field officer C (P), branch manager A (B)).
- [ ] NIDA verification result and duplicate warnings shown; provider-derived results are labelled as simulated (provider_mode = SIMULATED).
- [ ] Consents recorded with type and the location of the signed paper copy.
- [ ] Group create, add and remove members, and lifecycle actions; a refusal such as one group per centre shows the server's rule-cited reason.
- [ ] Record death (D-10): certificate uploaded through documents, request goes to the checker's inbox; the screen shows its pending state.
- [ ] Member identity screens are sensitive screens (#03) and are audited on view.
- [ ] Contract tests against the customer-origination stub; tests named after the requirement IDs whose UI they cover.
