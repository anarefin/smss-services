package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;

/**
 * §15.5 input: one loan for provisioning.
 *
 * @param loanId caller's loan reference
 * @param outstandingPrincipal outstanding principal
 * @param loanClass class from classification
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public record LoanExposure(
        String loanId,
        Amount outstandingPrincipal,
        LoanClass loanClass) {
}
