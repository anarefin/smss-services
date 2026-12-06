# 19: Formal recovery actions, external collectors and recovery charges

**Requirements:** FR-COL-042, FR-COL-043, FR-COL-044, BR-COL-002, BR-COL-003

**What to build:** Once a case is recovery_eligible, staff start recovery actions (demand letter, collateral seizure, guarantor demand, external collector, legal action) and the case moves to in_recovery. External collectors are registered with their licence number, and assigning a case shares only the fields the case needs and is logged; payments they report are still validated as receipts. Only charges in the borrower's agreement can be claimed. Collateral disposal is driven here while loan-servicing records collateral and proceeds.

**Blocked by:** #18 Reg. 56 recovery notice and the 14-day lock; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] BR-COL-003 / FR-COL-042: a collector cannot be registered without a licence number; assigning a case to an unregistered collector is rejected; each assignment is logged and audited.
- [ ] FR-COL-042: the data shared with a collector is limited to the fields the case needs (defined in the contract), and a payment from a collector report goes through receipt validation and emits PaymentReceived only when valid.
- [ ] BR-COL-002 / FR-COL-043: a recovery charge type is available only when the loan agreement contains a matching clause; otherwise the request is rejected with a stable problem+json code.
- [ ] FR-COL-044: a collateral-seizure action drives the disposal case per FR-LSV-071 by calling loan-servicing, which records collateral and proceeds; loan.CollateralReleaseDue is consumed so the case does not act on released collateral.
- [ ] Case moves recovery_eligible → in_recovery → closed; a recovery action on a case not yet recovery_eligible is rejected.
- [ ] Open question: where does collections read the agreement's charge clauses (loan view from loan-servicing or product version from customer-origination)? Not specified in the contracts.
- [ ] RLS test for collector_assignment and collector tables; tests named after each requirement ID.
