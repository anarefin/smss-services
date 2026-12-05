package com.smss.loanmath.accrual;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * §15.2 output: the day's accrual, the posted amount and any due-date true-up.
 *
 * @param accrualDate the day accrued
 * @param dailyAccrual outstanding × R ÷ 365, exact at 6 decimals
 * @param accruedAfter accruedBefore + dailyAccrual, exact at 6 decimals
 * @param postedAmount amount to post today, half-up to whole shillings (residue carried forward)
 * @param trueUp due-date adjustment so accrued interest equals scheduled interest (zero on other days)
 * @param postedAfter postedBefore + postedAmount + trueUp
 * @param stoppedBecause NONE, or the reason the accrual is zero
 * @param parametersUsed the rule values the result was calculated with, for the caller to record rule key and version
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#03")
public record AccrualResult(
        LocalDate accrualDate,
        BigDecimal dailyAccrual,
        BigDecimal accruedAfter,
        Amount postedAmount,
        Amount trueUp,
        Amount postedAfter,
        AccrualStop stoppedBecause,
        List<RuleValue<?>> parametersUsed) {

    public AccrualResult {
        parametersUsed = List.copyOf(parametersUsed);
    }
}
