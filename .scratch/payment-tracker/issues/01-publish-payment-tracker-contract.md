# 01: Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)

**Requirements:** None (contract publication; every SPEC ID is owned by a later ticket)

**What to build:** Before any implementation, publish the payment-tracker contract through a `contracts/payment-tracker/CC-NNN-...` branch so customer-origination, finance, loan-servicing, collections and integration-hub can code against stubs. It covers the payments API, the hub-facing inbound and evidence endpoints, every published event, the LoanPayout activity interface used by customer-origination's workflow, and the reporting view.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI 3.1 under base path `/api/payment-tracker/v1` declares POST /payments, GET /payments/{ptxId}, POST /payments/inbound (D-05), POST /payments/{ptxId}/evidence (D-05), plus any endpoint derived from the SPEC (e.g. creating a new attempt for an existing ptx_id); every state-changing POST requires `Idempotency-Key` and every error is RFC 9457 problem+json with a stable code listed in the file.
- [ ] Payment resource exposes ptx_id, direction, MFI, purpose (loan_payout, collateral_refund, overpayment_refund, collection), amount, channel, beneficiary or payer, attempts with state, and the three facts (instruction_accepted, settled, reconciled) each with source and time.
- [ ] One JSON Schema per published event using the §18.3 envelope: payments.AttemptStateChanged, payments.InboundPaymentRecorded, payments.PaymentSettled, payments.PaymentReversed, with the key payloads in CONTRACTS-INDEX.
- [ ] The LoanPayout activity interface (task queue, activity names, inputs/outputs) that customer-origination's workflow calls is published.
- [ ] `reporting-view.yaml` lists the stable columns for payments, attempts and facts (D-09).
- [ ] CONTRACTS.md, CONTRACTS-INDEX.md and a new `### CC-NNN` ledger section with one PENDING line per consumer (customer-origination, finance, loan-servicing, collections, integration-hub) are updated in the same branch and merged to main before any code that uses them.
- [ ] Open question: no contract tells payment-tracker that Finance has reconciled a payment (FR-SHR-041 "reconciled"); raise a change request in CHANGE-REQUESTS.md naming finance (event or API) rather than inventing one.
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
