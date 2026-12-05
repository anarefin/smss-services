package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.util.List;

/**
 * §15.5 output: PAR(x) for every requested x.
 *
 * @param totalOutstandingPrincipal total outstanding principal
 * @param points one per threshold, in request order
 * @param parametersUsed the rule values the result was calculated with, for the caller to record rule key and version
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public record ParResult(
        Amount totalOutstandingPrincipal,
        List<ParPoint> points,
        List<RuleValue<?>> parametersUsed) {

    public ParResult {
        points = List.copyOf(points);
        parametersUsed = List.copyOf(parametersUsed);
    }
}
