package com.smss.loanmath.penalty;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;

/**
 * Late penalty input for one loan-day (FR-LSV-011). Only call it where the agreement states a
 * penalty (BR-COL-002); the library does not know the agreement.
 *
 * @param date the loan-day (value date) the penalty is for
 * @param overdue overdue amounts at the end of that day
 * @param daysLate days late on that day (for example DPD from §15.4)
 * @param chargedToDate penalty already charged within the cap's scope (loan or instalment, the caller's choice)
 * @param graceDays product grace days: no penalty while {@code daysLate <= graceDays}
 * @param basis what the rate applies to
 * @param rate penalty rate and its period
 * @param cap maximum total penalty within the same scope as {@code chargedToDate}
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public record PenaltyRequest(
        LocalDate date,
        OverdueAmounts overdue,
        int daysLate,
        Amount chargedToDate,
        RuleValue<Integer> graceDays,
        RuleValue<PenaltyBasis> basis,
        RuleValue<PenaltyRate> rate,
        RuleValue<Amount> cap) {
}
