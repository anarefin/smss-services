# 05: Suite B – collection paths: E1 late sync, E2 partial/excess/unidentified, E3 cash short at hand-over

**Requirements:** §24.2 Suite B (E1, E2, E3)

**What to build:** Scenarios showing a late DFA sync is credited on the receipt date with no arrears created and a duplicate notification removed (E1); a partial payment is allocated interest, fees then principal, an excess goes to a liability and an unidentified payment to suspense (E2); and a cash shortage at hand-over does not touch the loan (E3).

**Blocked by:** #01 End-to-end harness: bring up the Compose stack, seed MFIs, drive provider-sim and simulated time; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); finance#01 Publish the finance contract; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view); payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)

**Status:** ready-for-agent

- [ ] E1: receipt value-dated to the receipt date after clock advance; no arrears; duplicate provider notification ignored.
- [ ] E2: allocation order interest → fees → principal; excess to liability; unidentified C2B to suspense; finance journals balance.
- [ ] E3: hand-over short; loan balance unchanged; shortage raised as an exception.
