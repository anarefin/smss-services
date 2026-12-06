# 11: Sms and Email ports with delivery reports

**Requirements:** D-06 (messaging port slice; no additional SPEC ID)

**What to build:** notifications sends SMS and email through the provider-neutral ports to SIM-SMS and SIM-EMAIL. SMS delivery reports return through the callback intake and are published as hub.SmsDeliveryReport, so notice clocks wait for real delivery reports even in this edition.

**Blocked by:** #04 Outbound call resilience and masked request/response logging; #05 Signed callback intake, stored raw and processed asynchronously

**Status:** ready-for-agent

- [ ] Sms port: accepted message returns a message id; sender ID or 2-segment violation → FAILED with neutral reason code
- [ ] Delivery report → hub.SmsDeliveryReport (message id, final status, delivered at); 990–994 → final failed; 995 → no report, message stays non-final (FR-SHR-052)
- [ ] Email port delivers to the SIM-EMAIL SMTP endpoint only; no other SMTP host configured
- [ ] Messages and reports carry provider_mode = SIMULATED; MSISDNs/emails masked in logs; RLS test per new table
