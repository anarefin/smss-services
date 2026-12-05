# 14: SIM-BOT and SIM-FIU regulator inboxes

**Requirements:** SIM-BOT, SIM-FIU

**What to build:** A BoT regulator inbox that accepts return files, validates their structure against the interim return templates, and issues an acknowledgement reference or a rejection with a reason; testers can also inject BoT complaint referrals. An FIU inbox that accepts STRs in the interim goAML-style schema, validates them and returns an FIU reference or a rejection. Both inboxes are inspectable from the console.

**Blocked by:** #06 Outcome palette, signed callback delivery to the hub and outage windows

**Status:** ready-for-agent

- [ ] BoT return validated against the interim return template version it declares (OI-04); valid → acknowledgement reference; invalid → rejection with reason
- [ ] STR validated against the interim goAML-style schema version (OI-14); valid → FIU reference; invalid → rejection with reason
- [ ] File name containing REJECT, or a reject-next rule for an obligation → rejection with reason; otherwise acknowledgement reference
- [ ] `GET /sim/v1/bot/inbox` and `GET /sim/v1/fiu/inbox` list submissions with outcome and reference
- [ ] `POST /sim/v1/bot/complaint-referrals` injects a complaint referral and delivers it to the hub; requires Idempotency-Key; audited
- [ ] RLS test per new table; tests named after SIM-BOT and SIM-FIU rows
