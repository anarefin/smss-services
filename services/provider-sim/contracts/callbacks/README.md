# provider-sim callbacks (CC-005)

JSON Schemas (draft 2020-12) of every callback a simulator POSTs to the hub. They are provider-shaped: each
simulator uses its provider's own field names, status values, reason codes and references, so the integration-hub
adapter maps them to the port model and the outcome taxonomy (ACCEPTED, SUCCEEDED, FAILED, UNKNOWN, UNAVAILABLE).
The provider surfaces that trigger them list them under `webhooks` (`../providers/*.yaml`).

| File | Simulator / port | Sent after | Provider reference fields |
|---|---|---|---|
| `mm-payout-result.json` | SIM-MM / Payout | `POST /b2c/payments` | `TransactionID`, `ConversationID`, `ShortCode`, `ResultCode`, `ValueDate` |
| `mm-c2b-confirmation.json` | SIM-MM / Collection | console C2B trigger, approved USSD push | `TransID`, `BusinessShortCode`, `BillRefNumber`, `ValueDate` |
| `mm-ussd-push-result.json` | SIM-MM / Collection | `POST /c2b/ussd-push` | `CheckoutRequestID`, `ResultCode` |
| `mm-reversal.json` | SIM-MM / Payout, Collection | §19.4 trigger 908, console reversal | `ReversalTransactionID`, `OriginalTransactionID`, `ShortCode`, `ValueDate` |
| `bank-transfer-status.json` | SIM-BANK / Payout | `POST /payments` | `paymentId`, `endToEndId`, `debtorAccount`, `transactionStatus`, `valueDate` |
| `bank-credit-notification.json` | SIM-BANK / Collection | console credit, insurer proceeds | `entryReference`, `accountNumber`, `valueDate` |
| `bank-deposit-bounced.json` | SIM-BANK / Collection | console bounce | `entryReference`, `originalEntryReference`, `accountNumber`, `valueDate` |
| `sms-delivery-report.json` | SIM-SMS / Sms | `POST /messages` (none for numbers ending 995) | `messageId`, `to`, `status` |
| `crb-file-result.json` | SIM-CRB / CreditBureauFile | `POST /data-files` | `submissionId`, `status` |
| `crb-dispute.json` | SIM-CRB / CreditBureauFile | console dispute | `disputeNumber`, `accountNumber` |
| `bot-submission-result.json` | SIM-BOT / RegulatorySubmission | `POST /returns` | `submissionNo`, `acknowledgementRef`, `status` |
| `bot-complaint-referral.json` | SIM-BOT / RegulatorySubmission | console referral | `referralNo` |
| `fiu-submission-result.json` | SIM-FIU / FiuSubmission | `POST /reports` | `submissionId`, `fiuReference`, `status` |
| `ins-acknowledgement.json` | SIM-INS / Insurance | `POST /bordereaux`, `POST /claims` | `reference`, `status` |
| `ins-claim-decision.json` | SIM-INS / Insurance | console decision, auto-approve rule | `claimNumber`, `decision`, `payment.paymentReference`, `payment.valueDate` |
| `list-update.json` | SIM-LIST / ScreeningLists | console publish | `listId`, `version` |

## Delivery

- provider-sim sends each callback only to the hub's callback endpoint configured for the (MFI, profile) binding;
  that endpoint is published by integration-hub (integration-hub#01), not here (SIM-001: the only outbound call).
- Transport: `POST`, `Content-Type: application/json`, with provider-sim's Keycloak client-credentials JWT
  (`Authorization: Bearer`, D-14).
- Callbacks are provider-shaped and carry **no SMSS `Idempotency-Key`**. Headers on every callback:
  - `X-Sim-Delivery-Id`: UUID, one per delivery; retries of the same delivery reuse it.
  - `X-Sim-Profile`: the sending profile, e.g. `sim-mpesa`.
  - `X-Sim-Credential-Id`: id (never the secret) of the MFI's credential for the profile; tells the hub which MFI.
  - `X-Sim-Timestamp`: Unix seconds from the simulated clock (SIM-007).
  - `X-Sim-Signature`: `sha256=<hex>`.
- Deduplication is the hub adapter's job, on the provider transaction id in the body (`TransactionID`, `TransID`,
  `paymentId`/`bankReference`, `entryReference`, `messageId`, `submissionId`, `claimNumber`, …), as with a real
  provider. The hub's callback intake must therefore not run the chassis IdempotencyFilter on these deliveries.
- Every success callback carries the provider transaction id and the value date (enforced by `if`/`then` in the
  schemas, e.g. `mm-payout-result.json` final success, `bank-transfer-status.json` ACSC).
- Any 2xx acknowledges. Anything else is retried, [Default] 5 attempts with exponential back-off from 30 s on the
  simulated clock, unless the scenario drops the callback. Every attempt is in the callback log
  (`GET /api/provider-sim/v1/callbacks`).

## Signing (HMAC-SHA256 per provider profile)

```
signing_input = X-Sim-Timestamp + "." + raw_request_body_bytes
X-Sim-Signature = "sha256=" + lower_hex( HMAC-SHA256( key = secret(mfi, profile), signing_input ) )
```

- The secret is per MFI and per profile; the hub keeps the same secret with the binding. How it is shared is an open
  item (`../../CONTRACTS.md`, OPEN-QUESTIONS provider-sim #06).
- The hub verifies the signature with a constant-time compare and rejects a timestamp more than 300 s [Default] away
  from its chassis clock. Both sides read the same simulated time (SIM-007; propagation is an open item).
- A duplicate callback (§19.4 trigger 906, outcome DUPLICATE_CALLBACK) is a second delivery: new
  `X-Sim-Delivery-Id` (and timestamp and signature), the same body and therefore the same provider transaction id.
  It reaches the hub adapter, which must recognise it by the provider transaction id.

## Scenario variants (SIM-004)

| Outcome | What the hub receives |
|---|---|
| normal | signed, schema-valid body |
| DUPLICATE_CALLBACK | the same body twice, as two deliveries with different `X-Sim-Delivery-Id` |
| LATE_CALLBACK | the callback after a status query has already resolved the operation (§19.4 907) |
| OUT_OF_ORDER_CALLBACKS | a later callback (e.g. reversal, final) before an earlier one (interim, original) |
| MALFORMED_CALLBACK | a body that does not match the schema, or a wrong signature |
| UNSIGNED_CALLBACK | no `X-Sim-Timestamp` / `X-Sim-Signature` (§19.4 910); the hub rejects it and the status query settles |
| NO_CALLBACK | nothing (§19.4 903, 904; SIM-002: still on the statement) |
