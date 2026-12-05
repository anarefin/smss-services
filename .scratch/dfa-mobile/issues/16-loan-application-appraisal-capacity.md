# 16: Loan application, appraisal and capacity calculator

**Requirements:** §14.3 Applications module (no requirement ID)

**What to build:** The officer starts a new loan application for a member offline: guarantors, collateral, a business appraisal with photos and GPS, and the repayment capacity calculator (Kotlin loan-math port). When online, they can run a CRB enquiry. Submitting queues a submit-application command keyed by client UUID, so submitting twice can never create two applications. customer-origination validates and owns the application on sync.

**Blocked by:** #09 Loan view with schedule, arrears and dated payoff quote; #15 Member registration and group/centre work in the field

**Status:** ready-for-agent

- [ ] Application captures the fields in the customer-origination application contract, with guarantors (existing member or non-member) and collateral.
- [ ] Business appraisal stores photos (encrypted, chunked upload) and GPS.
- [ ] Capacity calculator uses the Kotlin loan-math port and matches the golden vectors; product limits and capacity thresholds come from local product definitions and the rule snapshot with key and version.
- [ ] CRB enquiry only when online; offline it is blocked with a localised reason; results are shown as simulated.
- [ ] Submitting twice (for example after a timeout) produces one application: the server answers `duplicate` with the original result.
