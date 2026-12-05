package com.smss.loanmath.dpd;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;
import java.util.List;

/**
 * §15.4 input. End-of-day semantics: all same-day receipts are already applied. Group loans: loan-servicing applies BR-LSV-004 on top.
 *
 * @param asOf as-of date (end of day)
 * @param instalments the loan's instalments
 * @param unpaidTolerance τ ([Default] TZS 0, at most TZS 1,000) from the rule engine; required, a value
 *        outside 0..1,000 is rejected with {@code LOAN_MATH_INVALID_PARAMETER}
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#04")
public record DpdRequest(
        LocalDate asOf,
        List<InstalmentDue> instalments,
        RuleValue<Amount> unpaidTolerance) {

    public DpdRequest {
        instalments = List.copyOf(instalments);
    }
}
