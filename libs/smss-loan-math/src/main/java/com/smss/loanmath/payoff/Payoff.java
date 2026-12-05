package com.smss.loanmath.payoff;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;
import java.util.List;

/**
 * §15.7 output: itemised payoff amount on D.
 *
 * @param payoffDate D
 * @param principal principal outstanding
 * @param interestAccrued interest accrued to D
 * @param fees fees due
 * @param penalties penalties due
 * @param total sum, whole shillings
 * @param parametersUsed the rule values the result was calculated with, for the caller to record rule key and version
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#06")
public record Payoff(
        LocalDate payoffDate,
        Amount principal,
        Amount interestAccrued,
        Amount fees,
        Amount penalties,
        Amount total,
        List<RuleValue<?>> parametersUsed) {

    public Payoff {
        parametersUsed = List.copyOf(parametersUsed);
    }
}
