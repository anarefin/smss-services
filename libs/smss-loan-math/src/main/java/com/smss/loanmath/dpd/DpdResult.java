package com.smss.loanmath.dpd;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.param.RuleValue;
import java.util.List;

/**
 * §15.4 output.
 *
 * @param daysPastDue max(0, asOf − due date of the oldest instalment with unpaid amount > τ)
 * @param oldestUnpaidInstalment number of the instalment that drives DPD, or null when DPD is 0
 * @param parametersUsed the rule values the result was calculated with, for the caller to record rule key and version
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#04")
public record DpdResult(
        int daysPastDue,
        Integer oldestUnpaidInstalment,
        List<RuleValue<?>> parametersUsed) {

    public DpdResult {
        parametersUsed = List.copyOf(parametersUsed);
    }
}
