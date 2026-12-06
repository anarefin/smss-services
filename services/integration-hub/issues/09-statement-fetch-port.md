# 09: StatementFetch port for wallet and bank statements

**Requirements:** D-05 (StatementFetch port slice; no additional SPEC ID)

**What to build:** Reconciliation consumers fetch daily wallet statements (SIM-MM) and bank statements (SIM-BANK, MT940 and CSV) through the provider-neutral StatementFetch port. The hub parses provider formats into a neutral statement model with value dates and provider references, so payment-tracker and reconciliation work against an independent source and settle payouts from statement evidence when a callback never arrived.

**Blocked by:** #07 Inbound money — C2B, USSD push, bank credits, reversals and unknown accounts

**Status:** ready-for-agent

- [ ] Statement for a date is fetched per MFI and account and returned in the neutral model (lines with provider txn id, amount, direction, value date)
- [ ] MT940 and CSV bank statements and wallet statements parse into the same model
- [ ] Duplicate line, unmatched line and one-day-delayed statement options on SIM-BANK surface faithfully (no silent de-duplication; delay → UNAVAILABLE/not-yet-available outcome)
- [ ] A payout whose callback was dropped appears in the fetched statement and is passed to payment-tracker as statement evidence (supports the SIM-002 acceptance)
- [ ] Fetched statements stored raw with provider_mode = SIMULATED; RLS test; idempotent retry allowed (read operation)
