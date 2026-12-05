# 04: Branch cash receipt captured, validated and emitted as PaymentReceived

**Requirements:** FR-COL-010, FR-COL-013, FR-COL-016

**What to build:** A branch cashier records a cash receipt on the web against a selected member and loan; collections validates it once and emits collections.PaymentReceived exactly once, so loan-servicing allocates it, finance posts it and notifications sends the borrower an SMS receipt. This is the tracer for the §16.4 receipt state machine (captured → validated), using the MFI-scoped receipt number. Collections never touches the loan balance.

**Blocked by:** #03 Due lists built from loan due positions; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view); notifications#01 Publish the notifications contract: consumed-event subscriptions, template administration, delivery-status read API and reporting view

**Status:** ready-for-agent

- [ ] FR-COL-010: every receipt stores receipt number (MFI-scoped for non-DFA), channel, provider transaction ID if any, payer phone, member, loan, amount, value date, capture date, captured by, device ID and GPS where applicable, and status.
- [ ] FR-COL-013: validation checks member and loan exist and belong to the MFI, loan is in a payable status, amount positive, value date not in the future and not before disbursement; each failure returns problem+json with a stable code and no receipt is validated.
- [ ] FR-COL-013: a valid receipt moves captured → validated and emits PaymentReceived (receipt, channel, value date, payer identity per D-02) exactly once, entity and outbox row in the same transaction.
- [ ] Repeating the request with the same `Idempotency-Key` returns the original result and emits nothing new.
- [ ] FR-COL-016: PaymentReceived carries what notifications needs for the borrower SMS (amount, loan, date, receipt number; balance and next due as provided via loan-servicing), and the 2-minute delivery target `[Default]` is read from the rule engine (key + version recorded), not hard-coded; the SMS template is an approved locked template.
- [ ] Amounts are BigDecimal / NUMERIC(18,2); value date and capture date are separate.
- [ ] Receipt table has `mfi_id`, RLS + FORCE and an RLS test; cross-MFI isolation test on the receipt endpoint.
- [ ] Audit record written for each capture and validation.
- [ ] Tests named after FR-COL-010, FR-COL-013, FR-COL-016; ≥90% line coverage on the service package.
