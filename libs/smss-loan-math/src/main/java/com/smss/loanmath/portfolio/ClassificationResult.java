package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.param.RuleValue;
import java.util.List;

/**
 * §15.5 output: one loan's class.
 *
 * @param loanId caller's loan reference
 * @param loanClass resulting class
 * @param heldForRestructure true when the restructured held class was kept
 * @param parametersUsed the rule values the result was calculated with, for the caller to record rule key and version
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public record ClassificationResult(
        String loanId,
        LoanClass loanClass,
        boolean heldForRestructure,
        List<RuleValue<?>> parametersUsed) {

    public ClassificationResult {
        parametersUsed = List.copyOf(parametersUsed);
    }
}
