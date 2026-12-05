package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;

/**
 * §15.5 input: one loan for portfolio at risk.
 *
 * @param loanId caller's loan reference
 * @param outstandingPrincipal outstanding principal
 * @param daysPastDue DPD
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public record LoanAtRisk(
        String loanId,
        Amount outstandingPrincipal,
        int daysPastDue) {
}
