package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * §15.3 output: a difference to post; value date, posting date and accounting period kept separate.
 *
 * @param component component
 * @param delta difference against what was posted (may be negative)
 * @param valueDate V
 * @param postingDate today
 * @param accountingPeriod accounting period of the posting date
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#09")
public record Adjustment(
        AdjustmentComponent component,
        Amount delta,
        LocalDate valueDate,
        LocalDate postingDate,
        YearMonth accountingPeriod) {
}
