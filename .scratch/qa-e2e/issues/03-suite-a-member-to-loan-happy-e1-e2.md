# 03: Suite A – member to active loan: happy paths, E1 duplicate/NIDA mismatch, E2 refusal

**Requirements:** §24.2 Suite A (happy path individual and group, E1, E2)

**What to build:** Scenarios that take an individual and a group member from registration through screening, application, approval, verified payout and loan activation; show a duplicate member or NIDA mismatch is held (E1); and show a refusal sends a coded notice within 7 days, with CRB enquiry only when consent exists (E2).

**Blocked by:** #01 End-to-end harness: bring up the Compose stack, seed MFIs, drive provider-sim and simulated time; aml#01 Publish the aml contract: screening, risk, eligibility flag, MLRO case and STR APIs; customer-origination#01 Publish the customer-origination contract; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events); loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view); notifications#01 Publish the notifications contract: consumed-event subscriptions, template administration, delivery-status read API and reporting view; payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)

**Status:** ready-for-agent

- [ ] Happy path individual and group: member ready, loan approved, payout confirmed by simulator evidence, loan active with schedule.
- [ ] E1: Given an existing member or a NIDA mismatch from SIM identity, when registering, then the member is held and not usable for applications.
- [ ] E2: Given a refused application, then a refusal SMS with coded reason is delivered within 7 days (simulated time) and no CRB enquiry exists unless consent was captured.
- [ ] Each scenario asserts simulator-derived records carry provider_mode = SIMULATED.
