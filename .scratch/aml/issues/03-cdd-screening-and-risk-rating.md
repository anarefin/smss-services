# 03: CDD screening against simulated sanctions and PEP lists with risk rating

**Requirements:** FR-CMP-050, FR-MEM-005 (ref: aml side of the onboarding call)

**What to build:** aml ingests the synthetic sanctions and PEP lists published through integration-hub (hub.ScreeningListPublished, ScreeningLists port, served by SIM-LIST). customer-origination calls POST /aml/screenings at onboarding and gets clear, hit_held or review plus a low / medium / high risk rating from configurable factors (PEP, sector, cash intensity, geography); near-matches go to review for the MLRO. GET /aml/members/{id}/risk returns the current rating.

**Blocked by:** #02 AML skeleton: boots on smss-chassis with schema, inbox, MLRO-only access baseline and health; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events); rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] Given a new list version is published, when hub.ScreeningListPublished arrives, then the list is loaded and later screenings use it; the screening records the list version used.
- [ ] Test FR-CMP-050 exact hit: Given a member whose name matches a UN-list entry, when screened, then the result is hit_held and an MLRO review item is created.
- [ ] Test FR-CMP-050 near-match: Given a deliberate near-match from SIM-LIST, then the result is review, not clear.
- [ ] Given no match, then the result is clear with a risk rating.
- [ ] Risk factors and weights come from configuration per MFI with the rule key and version recorded; no factor is hard-coded.
- [ ] Screening records derived from simulated lists carry provider_mode = SIMULATED.
- [ ] POST /aml/screenings requires Idempotency-Key; result and screening record saved with outbox/audit rows in one transaction.
- [ ] The response to customer-origination never reveals list details beyond the outcome code (tipping-off).
- [ ] Open question: which lists the FIU designates beyond the UN list (OI-14).
