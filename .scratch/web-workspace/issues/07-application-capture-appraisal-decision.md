# 07: Loan application capture, appraisal and decision

**Requirements:** UI for FR-ORG-001, FR-ORG-002, FR-ORG-003, FR-ORG-004, FR-ORG-005, FR-ORG-006, FR-ORG-010, FR-ORG-011, FR-ORG-012, FR-ORG-013, FR-ORG-020, FR-ORG-021, FR-ORG-022, FR-ORG-023, FR-ORG-030, FR-ORG-031

**What to build:** Branch staff capture individual and group applications with guarantors and documents. They run the eligibility check and a CRB enquiry, see the repayment capacity and record the appraisal. Approvers decide within their limits (approve, approve with changes, refuse with a coded reason) through the task inbox. Higher amounts route to the next level automatically. Processing time and approval expiry are visible.

**Blocked by:** #04 Single task inbox with SLA, priority, delegation and decide; #05 Member and group workspace; customer-origination#01 Publish the customer-origination contract

**Status:** ready-for-agent

- [ ] Application form captures every field in the customer-origination contract, including the credit-information consent, guarantors and documents (uploaded through documents with virus-scan status shown).
- [ ] Eligibility and capacity results show the rule key and version returned by the server; refusals show coded reasons in the user's language.
- [ ] CRB enquiry results are labelled as simulated.
- [ ] Decisions (approved, approved_with_changes, refused with reason code) are made from the task inbox; above-limit approvals show that they have been routed to the next level.
- [ ] Approval expiry and processing-time clocks are shown from server data, not computed in the UI.
