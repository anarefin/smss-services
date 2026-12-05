# 07: Suite C – event to books: posting failure, critical break, post-close item, corrected return

**Requirements:** §24.2 Suite C (E1–E4)

**What to build:** Scenarios showing a posting failure is held and posted once after the fix (E1); a critical reconciliation break blocks period close (E2); an item arriving after close posts in the open period with its original value date and recalculates interest (E3); and a submitted BoT return is corrected via the BoT procedure (E4).

**Blocked by:** #01 End-to-end harness: bring up the Compose stack, seed MFIs, drive provider-sim and simulated time; compliance-reporting#01 Publish the compliance-reporting contract; exceptions-recon#01 Publish the exceptions-recon contract; finance#01 Publish the finance contract; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] E1: failed posting held as an exception; after fix posted exactly once.
- [ ] E2: critical break open → period close refused.
- [ ] E3: late item posted in the open period with original value date; interest recalculated.
- [ ] E4: corrected return submitted to SIM-BoT via the correction procedure; original kept.
