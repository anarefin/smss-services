# 10: Month-end suite: classification freeze, provisioning, period close, BoT return, CRB file and rejection loop

**Requirements:** §24.2 Month-end

**What to build:** With simulated time advanced to month-end, a scenario freezes classification, posts the provisioning journal, closes the period, generates the BoT return from closed books, submits the CRB file and handles a rejection and resubmission.

**Blocked by:** #01 End-to-end harness: bring up the Compose stack, seed MFIs, drive provider-sim and simulated time; compliance-reporting#01 Publish the compliance-reporting contract; finance#01 Publish the finance contract; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events); loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Classification frozen at month-end; provisioning journal balances.
- [ ] Period closes; later postings go to the next open period.
- [ ] BoT return figures match the closed trial balance.
- [ ] CRB file rejected by SIM-CRB is corrected and resubmitted; acknowledgement recorded.
