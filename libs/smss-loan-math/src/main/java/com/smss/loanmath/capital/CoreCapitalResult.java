package com.smss.loanmath.capital;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.util.List;

/**
 * §15.8 output.
 *
 * @param coreCapital sum of the components
 * @param minimumCapital minimum compared against
 * @param surplusOrShortfall coreCapital − minimumCapital (negative is a shortfall)
 * @param meetsMinimum coreCapital ≥ minimumCapital
 * @param parametersUsed the rule values the result was calculated with, for the caller to record rule key and version
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#10")
public record CoreCapitalResult(
        Amount coreCapital,
        Amount minimumCapital,
        Amount surplusOrShortfall,
        boolean meetsMinimum,
        List<RuleValue<?>> parametersUsed) {

    public CoreCapitalResult {
        parametersUsed = List.copyOf(parametersUsed);
    }
}
