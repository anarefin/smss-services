package com.smss.loanmath.payoff;

import com.smss.loanmath.Api;
import com.smss.loanmath.NotYetImplementedException;
import com.smss.loanmath.Stability;

/**
 * §15.7 payoff quote: entry point. Used by loan-servicing (early settlement, payoff letters) and the DFA port.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#06")
public final class PayoffQuote {

    private PayoffQuote() {
    }

    /**
     * Amount that fully settles the loan on the payoff date.
     *
     * @throws NotYetImplementedException until smss-loan-math#06 ships
     */
    public static Payoff quote(PayoffRequest request) {
        throw new NotYetImplementedException("15.7 payoff quote", "smss-loan-math#06", "PayoffQuote.quote");
    }
}
