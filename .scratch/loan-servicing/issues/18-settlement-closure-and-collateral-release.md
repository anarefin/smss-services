# 18: Settlement, closure outcomes, settlement declaration and collateral release

**Requirements:** FR-LSV-061, FR-LSV-062, FR-LSV-063

**What to build:** When an open loan's balance reaches zero it closes as settled or settled_early, emitting LoanClosed with outcome and performance summary. A closing statement and settlement declaration with every FCP reg. 29(2) field is issued, signed by the MFI's authorised role, and logged. Settlement triggers refund of cash collateral and compulsory savings and starts a 30-day collateral release task that escalates at day 20 and day 30.

**Blocked by:** #13 Customer liability accounts, overpayments and LC-04 block; #14 Collateral register and collateral state machine; #17 Free monthly statements

**Status:** ready-for-agent

- [ ] FR-LSV-062: Given balance zero on an active, in_arrears or in_recovery loan, it closes as closed_settled (outcome settled or settled_early); zero balance is verified before closing; LoanClosed (outcome, max DPD, late-instalment count) is emitted (D-21).
- [ ] FR-LSV-061: A closing statement and settlement declaration containing every FCP reg. 29(2) field, signed by the authorised representative role configured per MFI, is produced via documents and logged as issued (BR-LSV-012).
- [ ] FR-LSV-063: On settlement, refunds of cash collateral and compulsory savings are requested as payouts from the segregated account (LiabilityMovement refund emitted).
- [ ] FR-LSV-063: Collateral release starts a 30-day deadline task (BR-LSV-013) and emits CollateralReleaseDue; release moves collateral to released and emits CollateralReleased.
- [ ] FR-LSV-063: Overdue release tasks escalate at day 20 and day 30 (exception.Raised with owner role and SLA, visible in conduct monitoring).
- [ ] Tests named after requirement IDs; ≥90 % line coverage on service package.
