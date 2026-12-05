# 08: Daily classification, month-end freeze and group default

**Requirements:** FR-LSV-032, FR-LSV-033

**What to build:** Classification is computed daily from DPD for monitoring and frozen at month-end as the official class, written into a per-loan monthly snapshot and emitted as LoanClassifiedMonthEnd for finance and compliance-reporting. Group memberships from GroupChanged let loan-servicing flag all member loans group_default when a member's arrears are not covered within the grace window.

**Blocked by:** #06 End-of-day DPD, arrears transitions and daily due position; customer-origination#01 Publish the customer-origination contract; smss-loan-math#05 Classification, provisioning and portfolio ratios (PAR)

**Status:** ready-for-agent

- [ ] FR-LSV-032: Daily class from DPD per BR-LSV-006 (0–5 Current, 6–30 Especially Mentioned, 31–60 Substandard, 61–90 Doubtful, >90 Loss) or BR-LSV-008 for housing loans; bands come from rule engine with rule key + version recorded, never hard-coded.
- [ ] FR-LSV-032: At month-end the class is frozen into the monthly snapshot (outstanding by component, DPD, class, provision rate) and LoanClassifiedMonthEnd is emitted; history is kept per loan per month and never overwritten.
- [ ] FR-LSV-033: Given a group member past due and the group has not covered it by the end of the grace window (same day as meeting [Default], rule engine), then every member loan in the group is flagged group_default and treated as past due (BR-LSV-004).
- [ ] FR-LSV-033: Open question: source of the meeting day for the grace window (institution.CentreChanged is not consumed by loan-servicing).
- [ ] customer.GroupChanged is consumed via the inbox to maintain local group memberships.
- [ ] RLS test for snapshot and group tables; tests named after requirement IDs; ≥90 % line coverage on service package.
