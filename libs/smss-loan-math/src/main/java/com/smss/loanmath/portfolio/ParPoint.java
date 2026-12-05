package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import java.math.BigDecimal;

/**
 * §15.5 output: PAR at one threshold.
 *
 * @param threshold x
 * @param atRiskPrincipal outstanding principal of loans with DPD > x
 * @param ratio atRiskPrincipal ÷ total outstanding principal (defined result when the total is zero)
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public record ParPoint(
        int threshold,
        Amount atRiskPrincipal,
        BigDecimal ratio) {
}
