# 03: Reporting store and CDC-fed reporting projector

**Requirements:** FR-SHR-110

**What to build:** A reporting projector inside this service reads row-level CDC from every owning service's schema, as described by each service's published reporting view, and builds denormalised, MFI-partitioned facts in the separate reporting database (D-09): loan portfolio daily facts, month-end snapshots, GL balances by period, receipts and complaints. Every report and return in this package reads only from this store. Tracer first with loan portfolio daily facts, then add the other fact families as configuration of the same projector.

**Blocked by:** #02 Service skeleton on smss-chassis with tenant context, inbox/outbox and health in Compose; cdc-relay#09 Row-level replication of published reporting views into the reporting database; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); customer-origination#01 Publish the customer-origination contract; finance#01 Publish the finance contract; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view); platform-compose#02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [ ] FR-SHR-110: reporting facts exist for loan portfolio daily facts, month-end snapshots, GL balances by period, receipts and complaints, each keyed by `mfi_id`
- [ ] Every reporting table has `mfi_id NOT NULL`, RLS and `FORCE ROW LEVEL SECURITY`; RLS test per table; cross-MFI isolation test shows MFI A cannot read MFI B facts
- [ ] Projector is read-only against source schemas and consumes only columns listed in the owner's published reporting view; an unknown or removed column fails loudly and raises exception.Raised rather than silently dropping data
- [ ] Projection is idempotent: replaying the same CDC rows (or a duplicate event in the inbox) leaves facts unchanged
- [ ] Consumed loan.* (activation, repayment, overdue, restructure, month-end classification, write-off, closure with performance summary, collateral release due/released, death recorded, liability movement, recovery received, collateral disposal settled, fee waived, insurance enrolled/claim opened/decided/proceeds applied), collections.RecoveryNoticeIssued, origination.ApplicationRefused and finance.* events are recorded in the inbox and update their facts
- [ ] Month-end snapshot is frozen at the cutoff and is not changed by later CDC rows (later corrections appear as new versions)
- [ ] Money held as NUMERIC(18,2); value date, posting date and accounting period kept as separate columns
- [ ] Tests named after FR-SHR-110; ≥90 % line coverage on the service package
