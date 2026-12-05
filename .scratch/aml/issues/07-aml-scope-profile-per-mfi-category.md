# 07: AML obligation scope switched on per MFI category profile

**Requirements:** FR-CMP-054

**What to build:** Which AML checks apply – screening, each monitoring rule, STR filing – is switched on per MFI by its category profile, so an MFI outside a given obligation is not screened or monitored for it.

**Blocked by:** #05 Event-driven transaction monitoring rules raising MLRO alerts; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] The profile per MFI category lists the active AML obligations; changes are maker-checker and audited.
- [ ] Test FR-CMP-054: Given an MFI whose category excludes a monitoring rule, when a triggering event arrives, then no alert is raised; for an MFI whose category includes it, an alert is raised.
- [ ] Screening and monitoring record which profile version applied.
- [ ] Open question: the mapping from MFI category to AML obligations (WP2 §10, OI-14) is not given; confirm the source and whether it lives in the rule engine.
