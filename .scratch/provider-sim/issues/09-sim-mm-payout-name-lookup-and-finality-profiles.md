# 09: SIM-MM payout, status query and name lookup across five profiles with finality rules

**Requirements:** SIM-MM, SIM-010

**What to build:** The mobile-money simulator serves B2C payouts with an asynchronous callback and status query, and account name lookup, for five profiles (sim-mpesa, sim-mixx, sim-airtel, sim-halopesa, sim-azampesa). Each profile carries deliberately different finality rules (which callback status is final, whether status query exists, reversal window, settlement lag) so FR-SHR-043 is exercised against different provider behaviours. Each payout debits the MFI's simulated float in the simulator's own wallet ledger, and the §19.4 payout and name-lookup triggers drive every payout exception route.

**Blocked by:** #06 Outcome palette, signed callback delivery to the hub and outage windows

**Status:** ready-for-agent

- [ ] SIM-010: each of the five profiles has its own finality rules (final callback status, status-query availability, reversal window, settlement lag); at least two profiles differ on every rule; profiles are configuration, not code
- [ ] Beneficiary MSISDN last three digits 000–899 → succeeded; final callback after 2 seconds [Default] (configurable simulator parameter per profile)
- [ ] 901 → failed: unregistered wallet; 902 → failed: wallet limit exceeded (provider reason codes)
- [ ] 903 → timeout, no callback; status query returns SUCCEEDED after 10 minutes (simulated time)
- [ ] 904 → timeout, no callback; status query returns FAILED
- [ ] 905 → accepted, stays pending for 24 hours, then FAILED
- [ ] 906 → succeeded with duplicate callback; 907 → succeeded with callback arriving after the status query resolved
- [ ] 908 → succeeded, then provider reversal one hour later (reversal callback and reversal ledger line)
- [ ] 910 → succeeded, callback unsigned
- [ ] Amount above the MFI's simulated float → failed: insufficient funds; float is never negative
- [ ] Name lookup: MSISDN last three digits 909 → registered name differs from the member name; otherwise the registered wallet name
- [ ] Every succeeded payout is a debit in the simulator's own wallet ledger in TZS with NUMERIC(18,2) money; ledger lines are never updated or deleted (reversals are new lines); RLS test per new table
- [ ] Tests named after SIM-MM trigger rows and SIM-010
