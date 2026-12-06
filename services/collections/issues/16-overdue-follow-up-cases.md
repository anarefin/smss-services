# 16: Overdue follow-up cases and contact logging

**Requirements:** FR-COL-030, FR-COL-031, FR-COL-033, FR-COL-034

**What to build:** When an instalment falls overdue, collections opens a follow-up case on the loan assigned to the loan's officer, with the lending policy's follow-up steps as tasks. Officers log each contact with an outcome; promises to pay move the case to promise_to_pay and a broken promise re-opens the next step. A hardship outcome can trigger a restructure request to loan-servicing. Routine due-date reminders stay notifications and are never case steps. The case closes when arrears clear or the loan closes.

**Blocked by:** #03 Due lists built from loan due positions; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-COL-030: Given loan.InstalmentOverdue, when it is consumed, then one open follow-up case exists for the loan (no duplicate for repeat events), assigned to the loan's officer, with steps from the rule engine (e.g. day 1 SMS, day 3 call, day 7 visit, day 14 supervisor visit `[Default]`; key + version recorded).
- [ ] FR-COL-031: a contact records type, date, time, who, outcome code (promise_to_pay, paid, unreachable, refused, dispute_raised, hardship), promise amount and date; unknown outcome codes are rejected with problem+json.
- [ ] FR-COL-031: a promise_to_pay moves the case open → promise_to_pay; when the promise date passes without payment the case returns to open and the next step is re-opened.
- [ ] FR-COL-033: due-date reminders (loan.InstalmentDueSoon) create no case or step.
- [ ] FR-COL-034: a hardship outcome lets the officer raise a restructure request to loan-servicing through its API; the request reference is stored on the case.
- [ ] loan.ArrearsCleared, loan.LoanClosed and loan.LoanWrittenOff close or update the case accordingly.
- [ ] Contact POST requires `Idempotency-Key`; RLS tests for followup_case and contact_log; tests named after each requirement ID.
