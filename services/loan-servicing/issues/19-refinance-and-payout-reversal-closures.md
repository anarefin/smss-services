# 19: Refinance and cancellation closures

**Requirements:** FR-LSV-043

**What to build:** A refinancing is a new origination whose payout settles the old loan internally: the old loan closes as closed_refinanced and both loans are linked. A payout reversal on an active loan, approved under maker-checker, closes the loan as cancelled with no remaining balance. Both emit LoanClosed with the outcome.

**Blocked by:** #18 Settlement, closure outcomes, settlement declaration and collateral release; customer-origination#01 Publish the customer-origination contract

**Status:** ready-for-agent

- [ ] FR-LSV-043: Given a PayoutConfirmed identifying a loan being refinanced, the old loan is settled internally from the new payout, closes as closed_refinanced with outcome refinanced, and both loans carry the link.
- [ ] FR-LSV-043: Open question: which PayoutConfirmed field identifies the loan being refinanced (not listed in the contract key payload).
- [ ] Payout reversal on an active loan (maker-checker) moves it to cancelled with outcome cancelled; no balance remains; transactions are reversed, never deleted.
- [ ] Tests named after requirement IDs; ≥90 % line coverage on service package.
