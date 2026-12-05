# 22: BoT-referred complaints and escalation to BoT

**Requirements:** FR-CMP-033, BR-CMP-006

**What to build:** A complaint referred by BoT (hub.ComplaintReferralReceived) opens with channel "BoT referral" and a 10-day response clock to BoT. A complainant who is not satisfied can have their complaint escalated to BoT, ending in `escalated_to_bot`.

**Blocked by:** #21 Complaint investigation, written decision and disputed-amount pause; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] FR-CMP-033 / BR-CMP-006: hub.ComplaintReferralReceived (inbox-recorded) creates a complaint with the BoT reference and a response due 10 days later, read from the rule engine with key and version recorded
- [ ] An extension of up to half the period can be recorded with reason and approver (maker-checker); a longer extension is refused with a stable code
- [ ] Response to BoT is sent through integration-hub and logged with who, when and reference
- [ ] Escalation moves a resolved, unsatisfied complaint to `escalated_to_bot`
- [ ] Open question: how the 10-day BoT clock counts (calendar vs working days) and how the "extension up to half" is granted – BR-CMP-006 does not say
- [ ] Tests named after FR-CMP-033, BR-CMP-006
