package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import java.time.LocalDate;

/**
 * §15.3 input: what was posted for a day. Inputs only; never restated.
 *
 * @param date value date of the day
 * @param accruedInterest interest accrual posted
 * @param penalty penalty posted
 * @param daysPastDue DPD recorded
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#09")
public record PostedDay(
        LocalDate date,
        Amount accruedInterest,
        Amount penalty,
        int daysPastDue) {
}
