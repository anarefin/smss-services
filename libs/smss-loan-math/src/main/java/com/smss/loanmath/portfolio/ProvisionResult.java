package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.util.List;

/**
 * §15.5 output: provisions per loan and the MFI total.
 *
 * @param loans per-loan provisions
 * @param total sum over loans
 * @param parametersUsed the rule values the result was calculated with, for the caller to record rule key and version
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public record ProvisionResult(
        List<LoanProvision> loans,
        Amount total,
        List<RuleValue<?>> parametersUsed) {

    public ProvisionResult {
        loans = List.copyOf(loans);
        parametersUsed = List.copyOf(parametersUsed);
    }
}
