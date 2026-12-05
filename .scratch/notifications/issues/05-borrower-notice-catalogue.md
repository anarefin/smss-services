# 05: Borrower notice catalogue for the standard notification events

**Requirements:** FR-SHR-051

**What to build:** Every standard borrower notice is wired from its event to a bilingual template: member registered, application received, refusal notice, approval, payout made, receipt, due reminder (T-1 day, from loan.InstalmentDueSoon), overdue reminder, monthly statement summary, reg. 56 recovery notice (plus letter), complaint acknowledgement and decision, settlement confirmation (loan closed), collateral release notice, plus fee charged and repayment reversed notices.

**Blocked by:** #04 Delivery reports, two retries and undelivered marking that gates notice clocks; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); compliance-reporting#01 Publish the compliance-reporting contract; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Each notice has a test named after FR-SHR-051 proving event → template (sw and en) → SMS.
- [ ] The due-reminder offset (T-1 day) is a [Default] taken from configuration with rule key and version recorded, not hard-coded.
- [ ] Refusal notice (origination.ApplicationRefused) and reg. 56 notice (collections.RecoveryNoticeIssued) record delivery so their clocks can gate on it.
- [ ] Money appears with thousand separators and "TZS"; dates DD/MM/YYYY in EAT.
- [ ] Open question: which service produces the paper letter for the reg. 56 notice (notifications has no Letter port; documents or collections may own it).
