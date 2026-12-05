package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import java.time.LocalDate;
import java.util.List;

/**
 * §15.5 input: portfolio at risk PAR(x).
 *
 * @param asOf as-of date
 * @param loans the portfolio
 * @param thresholds x values to report, for example 1, 30, 60, 90
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public record ParRequest(
        LocalDate asOf,
        List<LoanAtRisk> loans,
        List<Integer> thresholds) {

    public ParRequest {
        loans = List.copyOf(loans);
        thresholds = List.copyOf(thresholds);
    }
}
