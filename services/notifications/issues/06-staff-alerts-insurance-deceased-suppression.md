# 06: Staff alerts, insurance claim notices and suppression for deceased members

**Requirements:** None in SPEC.md (D-10, D-13; §18.4 finance and compliance events)

**What to build:** Staff receive email alerts through the hub Email port for finance.CapitalBreach / LiquidityBreach and compliance.ReturnReady / ReturnSubmitted / FileRejected. Borrowers (or estates) receive insurance claim opened and decided notices. When customer.MemberDeceased or loan.DeathRecorded arrives, all further SMS to that member are suppressed.

**Blocked by:** #05 Borrower notice catalogue for the standard notification events; finance#01 Publish the finance contract

**Status:** ready-for-agent

- [ ] Breach and return events reach the configured staff roles of that MFI only, by email through the hub, carrying provider_mode = SIMULATED.
- [ ] loan.InsuranceClaimOpened and loan.InsuranceClaimDecided produce the matching notices.
- [ ] Given a member is recorded deceased, then no SMS is sent to that member afterwards and the suppression is audited.
- [ ] Open question: who receives insurance claim notices for a deceased borrower (estate contact is not in any payload).
