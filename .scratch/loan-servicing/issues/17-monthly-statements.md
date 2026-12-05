# 17: Free monthly statements

**Requirements:** FR-LSV-060, BR-LSV-011

**What to build:** Every month each active loan gets a free statement with opening balance, payments with dates, allocation, charges, closing balance, next due, arrears and complaints contact. A summary goes to the borrower by SMS via StatementGenerated, and a PDF is produced through documents on request.

**Blocked by:** #06 End-of-day DPD, arrears transitions and daily due position; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] FR-LSV-060: Given an active loan at month-end, a statement is produced with opening balance, dated payments, allocation, charges, closing balance, next due, arrears and complaints contact; StatementGenerated (loan, month, document ref, balance) is emitted (D-01).
- [ ] FR-LSV-060: A statement for a month can be requested via the statements endpoint and rendered as PDF via documents; no fee is ever charged.
- [ ] Statement generation is idempotent per loan per month; tests named after requirement IDs; ≥90 % line coverage on service package.
