# 13: SIM-SMS and SIM-EMAIL message capture with delivery reports

**Requirements:** SIM-SMS, SIM-EMAIL

**What to build:** The SMS simulator accepts messages, enforces the MFI's sender ID and the 2-segment limit, keeps a per-MFI outbox and returns delivery reports to the hub after a delay. The email simulator is a built-in SMTP endpoint that captures every message into a per-MFI viewer and relays nothing. Testers inspect both outboxes through the console.

**Blocked by:** #06 Outcome palette, signed callback delivery to the hub and outage windows

**Status:** ready-for-agent

- [ ] SMS with a sender ID not registered for the MFI, or longer than 2 segments, is rejected with a provider reason code
- [ ] MSISDN ending 990–994 → undelivered with final failed report; ending 995 → no delivery report (FR-SHR-052); others → delivered report after a configurable delay
- [ ] `GET /sim/v1/sms/outbox` and `GET /sim/v1/email/outbox` list messages per MFI with cursor pagination
- [ ] SMTP endpoint captures every message and relays none; a test proves no outbound SMTP connection is opened (INT-005)
- [ ] Seeded undeliverable number ranges come from #03; RLS test per new table; tests named after SIM-SMS and SIM-EMAIL rows
