package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import java.math.BigDecimal;

/**
 * §15.5 output: required provision of one loan.
 *
 * @param loanId caller's loan reference
 * @param loanClass class
 * @param rate provision rate applied
 * @param required outstanding principal × rate, whole shillings
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public record LoanProvision(
        String loanId,
        LoanClass loanClass,
        BigDecimal rate,
        Amount required) {
}
