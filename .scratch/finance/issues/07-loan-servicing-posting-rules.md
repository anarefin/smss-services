# 07: Posting rules for loan-servicing events

**Requirements:** None by ID (§11.3 core posting rules for loan events; D-08, D-13)

**What to build:** Seed and test the posting rules for every loan-servicing event finance consumes so each produces the §11.3 journal. These are interest accrual, fees, repayment allocation and reversal, restructure, month-end reclassification, write-off, recovery, liability movements, collateral disposal, fee waiver and insurance events. Each is a data-only rule on the posting engine, proven with golden vectors.

**Blocked by:** #06 Posting failures held as pending postings; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] InterestAccrued (daily, non-Loss): Dr interest receivable / Cr interest income
- [ ] FeeCharged (penalty, other): Dr fees receivable / Cr fee income by type; FeeWaived reverses the receivable
- [ ] RepaymentAllocated: Dr collection clearing – channel (or officer cash in transit for DFA cash) / Cr interest receivable, fees receivable, loans receivable (principal) per the split; RepaymentReversed posts the exact reversal linked to the original journal
- [ ] LoanClassifiedMonthEnd reclassification: Dr loans receivable – new class / Cr loans receivable – old class
- [ ] LoanWrittenOff: Dr loan loss provision / Cr loans receivable – loss, interest receivable (if any); written-off memorandum updated
- [ ] RecoveryReceived (after write-off): Dr collection clearing / Cr recovery income
- [ ] LiabilityMovement (receive, refund, transfer, overpayment), CollateralDisposalSettled, LoanRestructured and the D-13 insurance events (premium charged, remitted, claim decided, proceeds applied) each post per a documented rule
- [ ] Each rule has a golden-vector test; replay of any event posts once
- [ ] Open question: account mapping for insurer payable/commission and collateral-disposal costs is not given in §11.3 (D-13, D-08 name the events only)
