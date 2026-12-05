# 21: Rules, document templates and MFI parameters

**Requirements:** UI for FR-SHR-010, FR-SHR-011, FR-SHR-014, FR-ORG-045, FR-SHR-061

**What to build:** Authorised users view the rule set that applies to their MFI, including future-dated versions, and propose new rule versions within platform limits for a checker to approve. MFI admins version and approve the KFS, agreement and notice templates for each language and preview their rendering.

**Blocked by:** #04 Single task inbox with SLA, priority, delegation and decide; customer-origination#01 Publish the customer-origination contract; documents#01 Publish the documents contract; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] Rule list shows key, jurisdiction, version, effective-from date and status; future-dated versions are visible from publication.
- [ ] A new rule version goes through maker-checker; the server refuses values outside platform limits with the rule key shown.
- [ ] Template versions per language with approval and preview; an approved version is read-only.
