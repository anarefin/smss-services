package com.smss.loanmath.ear;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.util.List;

/**
 * §15.6 output, rates as decimal fractions.
 *
 * @param periodicRate internal rate i per period
 * @param nominalAnnualRate i × m
 * @param effectiveAnnualRate (1 + i)^m − 1
 * @param iterations solver iterations used
 * @param parametersUsed the rule values the result was calculated with, for the caller to record rule key and version
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#07")
public record EarResult(
        BigDecimal periodicRate,
        BigDecimal nominalAnnualRate,
        BigDecimal effectiveAnnualRate,
        int iterations,
        List<RuleValue<?>> parametersUsed) {

    public EarResult {
        parametersUsed = List.copyOf(parametersUsed);
    }
}
