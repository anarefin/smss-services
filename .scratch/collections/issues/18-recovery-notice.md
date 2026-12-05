# 18: Reg. 56 recovery notice and the 14-day lock

**Requirements:** FR-COL-040, FR-COL-041, BR-COL-001

**What to build:** Before any recovery action, the borrower gets a 14-day written notice generated from an approved template in their language, delivered by hand (signed acknowledgement), registered post, or SMS plus letter. Its delivery date starts the clock; recovery actions stay locked until 14 days have passed. Each MFI chooses whether the notice is issued automatically at first overdue (default) or when follow-up escalates to recovery, pending counsel's answer on LC-05. Issuing emits RecoveryNoticeIssued.

**Blocked by:** #16 Overdue follow-up cases and contact logging; documents#01 Publish the documents contract; notifications#01 Publish the notifications contract: consumed-event subscriptions, template administration, delivery-status read API and reporting view

**Status:** ready-for-agent

- [ ] FR-COL-041: the issue trigger is an MFI setting from the rule engine (first overdue `[Default]` or on escalation; key + version recorded); under the default, the first InstalmentOverdue for a loan creates the notice.
- [ ] FR-COL-040: the notice is generated through documents from an approved template in the borrower's language; delivery method is one of hand (signed acknowledgement), registered post, or SMS plus letter.
- [ ] BR-COL-001: Given a notice delivered on date D, when a recovery action is requested before D + 14 days (`[Default]` notice period from the rule engine, key + version), then it is rejected with a stable problem+json code; on or after D + 14 it is allowed.
- [ ] Recording delivery sets delivered on and eligible from, moves the case to notice_issued, and emits RecoveryNoticeIssued (delivered on, eligible from) in the same transaction; at eligible from the case moves to recovery_eligible.
- [ ] Recovery-notice POST requires `Idempotency-Key`; no notice without a delivery date ever unlocks recovery.
- [ ] RLS test for recovery_notice; tests named after FR-COL-040, FR-COL-041 and BR-COL-001.
- [ ] The recovery notice carries a correlationId; the 14-day lock starts from notifications.NoticeDelivered for that id; NoticeUndelivered keeps the lock unstarted and creates a task for physical delivery (G2).
