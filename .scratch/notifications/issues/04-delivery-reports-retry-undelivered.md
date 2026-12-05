# 04: Delivery reports, two retries and undelivered marking that gates notice clocks

**Requirements:** FR-SHR-052

**What to build:** hub.SmsDeliveryReport updates each message's final status. A failed delivery is retried twice; after that the notice is marked undelivered, so the 7-day refusal and 14-day recovery-notice clocks owned by other services do not start on an undelivered SMS. SIM-SMS delivery-report triggers exercise both paths.

**Blocked by:** #03 Tracer: member registered event to SMS through the hub with MFI sender ID and language templates

**Status:** ready-for-agent

- [ ] Delivery reports are stored with status and delivered-at; duplicates are ignored.
- [ ] Test FR-SHR-052 delivered: Given SIM-SMS reports delivered, then the notice is delivered with that timestamp.
- [ ] Test FR-SHR-052 undelivered: Given SIM-SMS reports failure three times (original plus two retries), then the notice is marked undelivered and no further attempt is made.
- [ ] Retry count is configurable (default 2).
- [ ] The delivered / undelivered outcome is exposed through the mechanism agreed in #01 so notice clocks can gate on it.
- [ ] Given a delivery report for a notice requested with correlationId C, then notifications.NoticeDelivered(C, deliveredAt) is written to the outbox in the same transaction (G2).
- [ ] Given two retries fail, then notifications.NoticeUndelivered(C) is published once and the notice is marked undelivered.
