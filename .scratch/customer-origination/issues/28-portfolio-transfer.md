# 28: Apply portfolio transfers

**Requirements:** None in SPEC (D-22)

**What to build:** When institution-iam publishes a portfolio transfer, the service reassigns the affected centres' members, groups and open applications to the new officer and branch with history, then acknowledges the transfer so the PortfolioTransfer workflow can complete.

**Blocked by:** #07 Groups, memberships and group lifecycle; #12 Loan application capture, submit and withdraw; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] institution.PortfolioTransferred consumed via inbox; reassignment effective from the transfer date with history kept
- [ ] Acknowledgement posted to institution-iam after commit; redelivery does not reassign twice
- [ ] Tests named after D-22
