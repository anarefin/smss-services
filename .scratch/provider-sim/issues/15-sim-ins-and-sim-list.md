# 15: SIM-INS insurer and SIM-LIST screening lists

**Requirements:** SIM-INS, SIM-LIST

**What to build:** An insurer simulator that receives bordereaux and claims against seeded master policies, acknowledges them, takes claim decisions (approve, partial, reject) from the console, and pays approved proceeds through SIM-BANK. A screening-list simulator that serves synthetic sanctions and PEP list versions with deliberate near-matches and publishes a new list version on demand.

**Blocked by:** #11 SIM-BANK transfers, deposits, bounces and MT940/CSV statements

**Status:** ready-for-agent

- [ ] Bordereaux and claims are acknowledged with an insurer reference
- [ ] A claim with no console decision stays pending; an auto-approve rule can be set per policy
- [ ] `POST /sim/v1/ins/claims/{id}/decision` (approve, partial, reject) delivers the decision to the hub; approved/partial proceeds are paid as a SIM-BANK credit; requires Idempotency-Key; audited
- [ ] SIM-LIST serves synthetic sanctions and PEP lists containing deliberate near-matches to the seeded population; no real list data
- [ ] `POST /sim/v1/lists/{list}/publish` creates a new list version and notifies the hub; earlier versions remain retrievable
- [ ] RLS test per new table; tests named after SIM-INS and SIM-LIST rows
