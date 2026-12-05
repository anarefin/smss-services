# 15: Reconciliation, exceptions queue and capital and liquidity monitoring

**Requirements:** UI for FR-FIN-020, FR-FIN-021, FR-FIN-022, FR-FIN-023, FR-FIN-040, FR-FIN-041, FR-FIN-042, FR-SHR-080, FR-SHR-081

**What to build:** Finance staff import bank and wallet statements, review auto-matches and match the rest by hand, and see the daily control results and critical breaks that block close. Every role works its exceptions in one queue from exceptions-recon (assign, resolve), filtered by severity and owner role. The finance lead sees daily capital and liquidity ratios and opens and follows capital restoration plans after a breach.

**Blocked by:** #04 Single task inbox with SLA, priority, delegation and decide; exceptions-recon#01 Publish the exceptions-recon contract; finance#01 Publish the finance contract

**Status:** ready-for-agent

- [ ] Statement import upload (simulated statements from provider-sim are labelled simulated); match review with manual match and unmatch through the owner's API.
- [ ] Daily controls shown pass/fail; critical breaks show that they block month-end close.
- [ ] Exceptions queue uses exceptions-recon list, assign and resolve with cursor pagination and `Idempotency-Key` on actions.
- [ ] Capital and liquidity ratios with thresholds shown from the server with rule key and version; a breach shows the restoration-plan case.
