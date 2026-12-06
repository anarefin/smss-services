# 15: PeriodClose workflow and closed-period rules

**Requirements:** FR-FIN-050, FR-FIN-051

**What to build:** A finance lead starts month-end close with POST /periods/{id}:close, which runs the PeriodClose workflow through its checklist. Every checklist item must pass before close completes, ending with finance-lead approval with MFA. Branch days must be closed, or provisionally closed with no critical exception, and DPD and classification frozen. Accrual, provisioning and pending postings must be complete or approved. Reconciliations must pass and the trial balance must balance. On completion finance emits `finance.PeriodClosed`. A closed period accepts no postings: late items post in the open period with their original value date. There is no reopening, only a 13th adjustment period for the year-end audit.

**Blocked by:** #06 Posting failures held as pending postings; #11 Daily reconciliation controls and critical breaks; #12 Month-end provisioning; exceptions-recon#01 Publish the exceptions-recon contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); smss-chassis#16 Temporal worker and workflow conventions (tenant-aware workers, deterministic IDs, activity idempotency)

**Status:** ready-for-agent

- [ ] Flyway creates close run table (year, month, status, checklist); `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-FIN-050: Close runs as a durable workflow; each checklist item records pass/fail with evidence; branch-day state comes from `institution.BranchDay*` events and open blockers from `exceptions.StatusChanged`
- [ ] FR-FIN-050: Given any checklist item failing, when the workflow evaluates, then the close waits and lists the blocking items; given all pass and finance-lead approval with MFA (via institution-iam task), then the period closes and `finance.PeriodClosed` is saved to the outbox in the same transaction
- [ ] FR-FIN-050: GET /gl/trial-balance?period= returns a balanced trial balance for the period
- [ ] FR-FIN-051: Given a closed period, when an event with a value date in it arrives, then it posts in the open period keeping its original value date
- [ ] FR-FIN-051: Any attempt to reopen a closed period is refused with problem+json (stable code)
- [ ] FR-FIN-051: Postings to the 13th adjustment period need finance-lead and CEO approval and are allowed only for year-end audit
- [ ] POST /periods/{id}:close requires Idempotency-Key; a second start of a running close returns the same run
- [ ] Tests named after FR-FIN-050 and FR-FIN-051; ≥90 % line coverage on the service package
