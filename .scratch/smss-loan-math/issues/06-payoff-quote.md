# 06: Payoff quote

**Requirements:** §15.7

**What to build:** loan-servicing (early settlement, payoff letters) and the DFA ask the library for the amount that fully settles a loan on date D. The result itemises principal outstanding, interest accrued to D, and fees and penalties due, with no future interest and no early-settlement fee. Released as a minor version with vectors.

**Blocked by:** #03 Daily accrual with due-date true-up

**Status:** ready-for-agent

- [ ] Payoff(D) = principal outstanding + interest accrued to D + fees and penalties due; each component is returned separately and the total is rounded to the shilling.
- [ ] No interest after D and no early-settlement fee component exists (BR-LSV-003; LC-02).
- [ ] Given TV-SCH-01 after instalment 2 is paid and D is mid-period, when a payoff is quoted, then interest equals the accrual from the last due date to D per §15.2 and principal equals 686,162.
- [ ] Given D equals a due date, then accrued interest equals the scheduled interest of that instalment (consistent with the §15.2 true-up).
- [ ] Golden vectors (e.g. TV-PAY-*) are added to the JSON bundle.
- [ ] 100 % branch coverage on this capability.
