# 10: Centre meetings, attendance and monthly attendance summary

**Requirements:** FR-COL-003

**What to build:** An officer records a centre meeting (date, start and end time, GPS, attendance per member, collections taken, financial-education topic delivered under reg. 57, notes). Attendance feeds repeat-loan eligibility through a monthly collections.AttendanceSummarised per member (D-21). When two devices capture the same meeting, present marks are unioned and conflicting marks go to the supervisor (§14.7).

**Blocked by:** #03 Due lists built from loan due positions; customer-origination#01 Publish the customer-origination contract

**Status:** ready-for-agent

- [ ] FR-COL-003: a meeting record stores date, start and end time, GPS, attendance per member (present, absent, excused), collections linked to receipts, financial-education topic and notes; creating it requires `Idempotency-Key`.
- [ ] Attendance values outside present/absent/excused are rejected with problem+json.
- [ ] Two captures of the same meeting from different devices produce the union of present marks; a member marked present on one and excused/absent on the other raises a supervisor review task.
- [ ] A monthly scheduler emits AttendanceSummarised (member, month, meetings held, attended) once per member per month, with the summary record and its outbox row in one transaction; a re-run produces no duplicates.
- [ ] RLS test for meeting and attendance tables; tests named after FR-COL-003.
