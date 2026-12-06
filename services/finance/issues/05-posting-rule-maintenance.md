# 05: Versioned posting rules under maker-checker

**Requirements:** FR-FIN-010

**What to build:** Posting rules are data. Event type plus attributes (product, channel, component, fee type) map to a journal template made of account selectors, debit/credit sides and an amount expression. A finance user proposes a new rule version, an approval task is raised in institution-iam, and the version takes effect only after `institution.TaskDecided` approves it. Each journal records the rule version that produced it.

**Blocked by:** #04 Posting engine tracer: LoanActivated to balanced journal; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-FIN-010: Given a rule change, when submitted (with Idempotency-Key), then a new version is created in pending state and a task is raised via institution-iam POST /tasks; the current version keeps posting
- [ ] FR-FIN-010: Given an approving `institution.TaskDecided`, when consumed, then the new version becomes effective and later postings record its rule id and version; a rejection leaves the old version effective
- [ ] FR-FIN-010: The maker cannot approve their own change (re-checked on TaskDecided)
- [ ] Rule selection matches on event type plus product, channel, component and fee type; a template whose lines can never balance is refused at submission with problem+json
- [ ] Old rule versions are never updated or deleted; audit record per change
- [ ] New tables carry `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] Tests named after FR-FIN-010; ≥90 % line coverage on the service package
