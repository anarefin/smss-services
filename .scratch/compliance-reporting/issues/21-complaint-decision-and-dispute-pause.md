# 21: Complaint investigation, written decision and disputed-amount pause

**Requirements:** FR-CMP-032, FR-CMP-034

**What to build:** An assigned officer investigates (under_investigation), records the resolution and issues the final decision in writing (SMS + letter) stating the right to refer to BoT; only then can the complaint be resolved and later closed. While a complaint linked to a loan is open, the loan carries a flag visible in collections and recovery steps on the disputed amount pause until it is resolved.

**Blocked by:** #20 Complaint capture, acknowledgement and SLA clocks; documents#01 Publish the documents contract; notifications#01 Publish the notifications contract: consumed-event subscriptions, template administration, delivery-status read API and reporting view

**Status:** ready-for-agent

- [ ] FR-CMP-032: decision letter generated through documents; compliance.ComplaintDecided published with decision letter ref and BoT referral right; notifications sends SMS
- [ ] Guard: moving to `resolved` without a written decision fails with a stable problem+json code
- [ ] States follow received → acknowledged → under_investigation → resolved → closed; illegal transitions rejected
- [ ] FR-CMP-034: compliance.ComplaintOpened carries loan and disputed amount so collections flags the loan; compliance.ComplaintResolved (outcome) lifts the pause [Default] – whether the pause applies is read from the rule engine with key and version recorded
- [ ] Every transition writes a complaint_event, audit record and outbox row in one transaction
- [ ] Tests named after FR-CMP-032, FR-CMP-034
