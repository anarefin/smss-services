# 08: Penalty charging and repayment allocation waterfall (pure functions)

**Requirements:** §15.3 (supporting), BR-LSV-002 (calculation only; rule owned by loan-servicing)

**What to build:** Loan-servicing, the back-dated recalculation and migration's history replay all need the same late-penalty and allocation arithmetic. The library exposes two pure functions: penalty due for a loan-day (inputs: overdue amounts, days late, grace days, penalty basis, rate and cap passed in by the caller from the rule engine) and allocation of a payment across components and instalments in the order given as a parameter (default order from FR-LSV-020: overdue interest, overdue fees and penalties, overdue principal oldest first, then current-due, then future principal). No regulatory value is hard-coded. Released as a minor version with golden vectors.

**Blocked by:** #01 Published versioned artifact – public calculation API surface, money/rounding conventions and golden-vector bundle format; #04 Days past due (DPD) with unpaid tolerance

**Status:** ready-for-agent

- [ ] Given an allocation order parameter and a payment, then components are filled strictly in that order, oldest instalment first, and any remainder is returned as overpayment (never silently applied).
- [ ] Given a partial payment, then the result shows paid amount per component per instalment and the instalment statuses (paid, partially_paid, overdue).
- [ ] Penalty is zero within grace days, never exceeds the cap passed in, and is a separate component from fees.
- [ ] All inputs that are regulatory or product values (grace, rate, cap, order) are parameters; the caller records rule key and version.
- [ ] Golden vectors (e.g. TV-ALLOC-*, TV-PEN-*) added to the JSON bundle; 100 % branch coverage.
- [ ] Decision (proposed, see DECISIONS-PROPOSED.md G7): penalty and allocation live in smss-loan-math as parameterised pure functions; loan-servicing owns the rule values and the order.
