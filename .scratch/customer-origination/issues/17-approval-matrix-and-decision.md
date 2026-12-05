# 17: Approval matrix and approval decisions

**Requirements:** FR-ORG-020, FR-ORG-030, FR-ORG-031 (+ D-24)

**What to build:** The MFI configures approval levels per product as amount and cumulative exposure bands, each naming a role and one or two approvers. A recommended application is routed to the right level as an institution-iam approval task (MakerChecker workflow with SLA and escalation); the approver approves, approves with changes or returns for information, and approval emits origination.LoanApproved.

**Blocked by:** #11 Repeat-loan eligibility on loan closure; #15 Appraisal: eligibility, repayment capacity and recommendation; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Approval matrix per product: amount bands and cumulative exposure bands, role and approver count (1 or 2); defaults (≤ TZS 1,000,000 branch manager; ≤ 5,000,000 regional manager; above, credit committee of two) seeded as [Default] configuration, not code
- [ ] Recommend creates an institution-iam task with type, business key, amount, required permission, maker and SLA; level raised by one for written-off history (FR-MEM-041) or DSR override
- [ ] On institution.TaskDecided the guard is re-checked: approver within limit, signed in with MFA, not the maker; DFA approval refused above branch-manager level
- [ ] Decisions approved, approved_with_changes (amount, tenor, rate, conditions), returned_for_information; each records approver, level, timestamp, reason code and comment
- [ ] approve (pending_approval → approved) saves decision and origination.LoanApproved (terms) outbox row in one transaction; approved_with_changes terms are within product range
- [ ] RLS test for decision and approval-matrix tables; tests named after FR-ORG-020, FR-ORG-030, FR-ORG-031
