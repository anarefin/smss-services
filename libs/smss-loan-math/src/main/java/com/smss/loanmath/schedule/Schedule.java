package com.smss.loanmath.schedule;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.util.List;

/**
 * §15.1 output: a full repayment schedule.
 *
 * @param instalmentAmount interest plus principal without the financed fee: the equal instalment A
 *        (annuity) or the first instalment (equal principal)
 * @param lines instalments in order; the last closes the balance at exactly zero
 * @param totalInterest sum of interest
 * @param totalFees sum of financed fees
 * @param totalRepayable sum of instalments
 * @param parametersUsed the rule values the result was calculated with, for the caller to record rule key and version
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#02")
public record Schedule(
        Amount instalmentAmount,
        List<ScheduleLine> lines,
        Amount totalInterest,
        Amount totalFees,
        Amount totalRepayable,
        List<RuleValue<?>> parametersUsed) {

    public Schedule {
        lines = List.copyOf(lines);
        parametersUsed = List.copyOf(parametersUsed);
    }
}
