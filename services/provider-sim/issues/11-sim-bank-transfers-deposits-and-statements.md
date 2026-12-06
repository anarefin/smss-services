# 11: SIM-BANK transfers, deposits, bounces and MT940/CSV statements

**Requirements:** SIM-BANK

**What to build:** A bank simulator with a profile per bank and a TIPS route: transfers carry a value date with same-day or next-day settlement, borrower deposits and transfers are triggered from the console, deposits can be bounced, and MT940 and CSV statements are generated from the simulator's own bank ledger with options to inject a duplicate line, an unmatched line or a one-day delay. Accounts are seeded per MFI including the segregated collateral account.

**Blocked by:** #06 Outcome palette, signed callback delivery to the hub and outage windows

**Status:** ready-for-agent

- [ ] Transfer to a destination account ending 99 → rejected: account closed
- [ ] Transfers carry value date and settle same-day or next-day according to the bank profile (and TIPS route)
- [ ] `POST /sim/v1/bank/{profile}/credits` records a borrower deposit or transfer as a ledger credit and notifies the hub
- [ ] `POST /sim/v1/bank/{profile}/bounces` bounces a deposit; the reversal line appears on the next statement (FR-LSV-027); the original line is never modified
- [ ] Statement options: duplicate line, unmatched line, or statement delayed by one day
- [ ] Statements available in MT940 and CSV via the statement download endpoint, generated only from the simulator ledger
- [ ] Money in TZS NUMERIC(18,2); RLS test per new table; tests named after SIM-BANK trigger rows
