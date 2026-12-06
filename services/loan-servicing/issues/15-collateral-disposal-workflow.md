# 15: Collateral disposal workflow per reg. 41

**Requirements:** FR-LSV-071

**What to build:** A long-running disposal workflow takes pledged collateral through demand notice, the notice lock, independent valuation, auction results and settlement. Sale below forced sale value is blocked in the first two auctions. Proceeds are applied to the loan through normal allocation, then costs, and any balance is refunded to the borrower; CollateralDisposalSettled is emitted.

**Blocked by:** #13 Customer liability accounts, overpayments and LC-04 block; #14 Collateral register and collateral state machine; smss-chassis#16 Temporal worker and workflow conventions (tenant-aware workers, deterministic IDs, activity idempotency)

**Status:** ready-for-agent

- [ ] FR-LSV-071: Disposal starts only with a demand notice issued and dated; status moves to under_disposal.
- [ ] FR-LSV-071: Next steps are locked for 60 days for mortgaged property, or the agreement's notice period otherwise (periods from rule engine/agreement, rule key + version recorded).
- [ ] FR-LSV-071: An independent registered valuer must be appointed and a valuation (market and forced sale value) recorded before any auction.
- [ ] FR-LSV-071: Given auction 1 or 2 with a sale price below forced sale value, the sale is blocked with a stable code; from auction 3 it may proceed.
- [ ] FR-LSV-071: Proceeds are applied to the loan (allocation order), then costs, and the balance refunded to the borrower via payment-tracker (purpose collateral_refund); CollateralDisposalSettled (proceeds, costs, applied, refund) emitted; collateral → disposed (BR-LSV-014).
- [ ] Workflow survives restart; each step is idempotent; tests named after requirement IDs; ≥90 % line coverage on service package.
