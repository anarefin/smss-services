package com.smss.loanmath.payoff;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;
import java.util.List;

/**
 * §15.7 output: itemised payoff amount on D. There is no early-settlement fee component (BR-LSV-003, LC-02).
 *
 * @param payoffDate D
 * @param principal principal outstanding
 * @param interestOverdue interest of instalments already fallen due and still unpaid; since 0.7.0
 * @param interestAccrued interest accrued from the last due date to D per §15.2, whole shillings
 *        (on the due date itself, the instalment's scheduled interest)
 * @param fees fees due
 * @param penalties penalties due
 * @param total sum of the components, rounded half-up to whole shillings
 * @param parametersUsed the rule values the result was calculated with (none: the payoff takes no rule value)
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#06")
public record Payoff(
        LocalDate payoffDate,
        Amount principal,
        Amount interestOverdue,
        Amount interestAccrued,
        Amount fees,
        Amount penalties,
        Amount total,
        List<RuleValue<?>> parametersUsed) {

    public Payoff {
        parametersUsed = List.copyOf(parametersUsed);
    }
}
