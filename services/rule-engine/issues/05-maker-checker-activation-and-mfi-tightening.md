# 05: Maker-checker activation of rule versions by two SSE compliance administrators, and MFI tightening

**Requirements:** FR-SHR-011

**What to build:** A new rule version is drafted by one SSE compliance administrator and takes effect only after approval by two SSE compliance administrators through the institution-iam task workflow; on approval the engine emits rule.RuleVersionApproved. MFIs may set a stricter value for rules marked mfi_may_tighten, never a looser one.

**Blocked by:** #03 Dated, versioned rule store seeded with the §4.2 Mainland rule set; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Submitting a draft creates an approval task through POST /tasks requiring two SSE compliance administrators; the maker cannot approve (D-24).
- [ ] Given institution.TaskDecided approves, then the version becomes approved, records approval reference and approvers, and rule.RuleVersionApproved is written to the outbox in the same transaction.
- [ ] A rejected or pending version is never applied by evaluate.
- [ ] Test FR-SHR-011 tightening: an MFI value stricter than the platform value is accepted for an mfi_may_tighten rule; a looser value, or any value for a rule not so marked, is refused with RULE_BLOCKED.
- [ ] MFI tightening rows carry mfi_id with RLS and an RLS test; each change is maker-checker and audited.
- [ ] Every create, approval and rejection writes an audit record.
