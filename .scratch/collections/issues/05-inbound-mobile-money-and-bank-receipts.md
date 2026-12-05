# 05: Inbound mobile money and bank receipts routed by receiving account

**Requirements:** FR-COL-011, FR-COL-012

**What to build:** When payment-tracker records an inbound C2B paybill, lipa-number or bank credit (payments.InboundPaymentRecorded, D-05), collections creates a receipt for the MFI that owns the receiving account, identifies the loan by the account number the payer entered (loan or member number), deduplicates by provider transaction ID, and validates it through the same path as branch cash. An officer can also start a mobile-money pull (USSD push) for a loan; the resulting confirmed payment arrives the same way. Duplicates are stored and linked, never counted.

**Blocked by:** #04 Branch cash receipt captured, validated and emitted as PaymentReceived; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events); payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)

**Status:** ready-for-agent

- [ ] FR-COL-011: the MFI is determined by the receiving account (paybill or bank account registered to that MFI), never by the typed reference alone; payments to an unknown account never reach any MFI (raised as a platform exception by the hub per D-05). A simulated payment to the reserved unknown paybill produces no receipt in any MFI.
- [ ] FR-COL-012: a second InboundPaymentRecorded with the same provider transaction ID for the same provider is stored with status duplicate, linked to the original, and emits no PaymentReceived.
- [ ] FR-COL-012: for DFA receipts, the same receipt number + device ID is a duplicate linked to the original (shared dedupe rule used by the sync tickets).
- [ ] Matched inbound payments go captured → validated and emit PaymentReceived exactly once; unmatched references are handed to the suspense flow (#07) rather than rejected.
- [ ] Officer-initiated mobile-money pull is requested through payment-tracker / integration-hub Collection port for the loan in the request; the receipt is created only from the confirmed inbound payment, with the provider transaction ID as settlement evidence.
- [ ] Receipts derived from provider data carry `provider_mode = SIMULATED`.
- [ ] Redelivered events are ignored via the inbox.
- [ ] Tests named after FR-COL-011 and FR-COL-012, using provider-sim scenario triggers; RLS test for any new table.
