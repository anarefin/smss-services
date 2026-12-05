# notifications – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Event-driven SMS (and email) with per-MFI sender ID, bilingual templates, 2-segment limit, delivery reports that gate legal notice clocks, marketing-consent filter.

---

### 13.4 Notifications (event)

- **FR-SHR-050** SMS through the integration hub to the SMS gateway
  (SIM-SMS in this edition; a licensed aggregator after 19.8), with
  sender ID per MFI. Templates per event and language, maximum 2 SMS
  segments; Kiswahili default where no preference.

- **FR-SHR-051** Standard notification events: member registered,
  application received, refusal notice, approval, payout made, receipt,
  due reminder (T-1 day **\[Default\]**), overdue reminder, monthly
  statement summary, reg. 56 notice (plus letter), complaint
  acknowledgement and decision, settlement confirmation, collateral
  release notice.

- **FR-SHR-052** Delivery reports stored; failed delivery retries twice
  then marks the notice undelivered so the 7-day refusal and 14-day
  notice clocks do not start on an undelivered SMS. SIM-SMS
  delivery-report triggers (19.4) exercise both paths.

- **FR-SHR-053** Marketing messages only to members with marketing
  consent (BR-MEM-006).
