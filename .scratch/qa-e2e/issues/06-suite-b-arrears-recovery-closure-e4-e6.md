# 06: Suite B – arrears, recovery and closure: E4 DPD, E5 recovery lock, E6 settled/written off/cancelled

**Requirements:** §24.2 Suite B (E4, E5, E6)

**What to build:** Scenarios showing DPD runs from the oldest unpaid instalment, an interest-only miss puts the balance in arrears and a group default is handled (E4); recovery is locked until notice delivery plus 14 days, with collateral sale rules (E5); and settled (declaration, 30-day collateral release, refund), written-off (no automatic eligibility) and cancelled closures (E6).

**Blocked by:** #05 Suite B – collection paths: E1 late sync, E2 partial/excess/unidentified, E3 cash short at hand-over; notifications#01 Publish the notifications contract: consumed-event subscriptions, template administration, delivery-status read API and reporting view; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] E4: DPD from oldest instalment; interest-only miss → whole balance in arrears; group default uncovered → group loan past due.
- [ ] E5: recovery refused before notice delivered + 14 days (simulated time), allowed after; an undelivered notice does not start the clock.
- [ ] E6: settlement declaration issued, collateral released within 30 days, refund made; write-off leaves member not auto-eligible; cancellation closes cleanly.
- [ ] Rule-based checks record rule key and version.
