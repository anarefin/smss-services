# 03: Tracer: member registered event to SMS through the hub with MFI sender ID and language templates

**Requirements:** FR-SHR-050

**What to build:** When customer.MemberRegistered arrives, notifications looks up the member's language and phone, renders the template for that event and language (Kiswahili when no preference), checks it fits in 2 SMS segments, and sends it through the integration-hub Sms port to SIM-SMS with the MFI's sender ID. The message and its state are stored.

**Blocked by:** #02 Notifications skeleton: boots on smss-chassis with schema, inbox and health in Compose; customer-origination#01 Publish the customer-origination contract; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] Test FR-SHR-050: Given a member with no language preference, when registered, then the SMS is in Kiswahili and sent with the MFI's sender ID.
- [ ] Given a member who chose English, then the English template is used.
- [ ] A rendered message over 2 segments is refused at template save and never sent; the segment limit is configurable.
- [ ] Message records carry provider_mode = SIMULATED and the hub correlation ID.
- [ ] Message record, outbox and audit rows commit in one transaction; the hub call happens after commit and is retry-safe.
- [ ] Personal data in stored messages and logs follows chassis masking.
