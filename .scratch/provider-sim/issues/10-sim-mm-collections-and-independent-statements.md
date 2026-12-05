# 10: SIM-MM collections, USSD push, reversals and statements from the simulator ledger

**Requirements:** SIM-002

**What to build:** Testers trigger borrower C2B payments to an MFI paybill or till (single or batch) and provider reversals through the console; the simulator records them in its own wallet ledger and sends callbacks to the hub. USSD push requests are answered by a simulated customer. Daily wallet statements are generated only from the simulator's own ledger, never from SMSS data, so a payout the simulator recorded as succeeded appears on the statement even if SMSS never received its callback, giving SMSS reconciliation an independent source.

**Blocked by:** #09 SIM-MM payout, status query and name lookup across five profiles with finality rules

**Status:** ready-for-agent

- [ ] Acceptance (SIM-002): Given SIM-MM is set to drop the callback for payout P, which it records as succeeded, when the next wallet statement is imported, then P appears as a statement line, the payment tracker records settled from statement evidence, and the loan is activated with the statement value date (provider-sim test asserts P is on the statement; the downstream half is verified in the qa-e2e suite)
- [ ] SIM-002: statements are produced only from the simulator ledger; a test proves no SMSS data source is read
- [ ] `POST /sim/v1/mm/{profile}/c2b-payments` accepts a single payment or a batch; requires Idempotency-Key; each payment is a ledger credit and a signed callback to the hub
- [ ] Payment to paybill 999999 → callback for an unknown account
- [ ] `POST /sim/v1/mm/{profile}/reversals` reverses an earlier transaction with a new ledger line and a reversal callback; the original line is untouched
- [ ] USSD push: payer MSISDN ending 2 → customer declines; ending 3 → does not answer (timeout); any other ending approves
- [ ] `GET /sim/v1/statements/{profile}/{account}?date=` downloads the daily wallet statement for that date (simulated clock)
- [ ] RLS test per new table; tests named after SIM-002 and the SIM-MM collection/USSD trigger rows
