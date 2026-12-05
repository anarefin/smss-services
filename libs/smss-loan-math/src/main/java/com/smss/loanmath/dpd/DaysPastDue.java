package com.smss.loanmath.dpd;

import com.smss.loanmath.Api;
import com.smss.loanmath.NotYetImplementedException;
import com.smss.loanmath.Stability;

/**
 * §15.4 days past due: entry point. Used by loan-servicing, collections, migration-service and the DFA port.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#04")
public final class DaysPastDue {

    private DaysPastDue() {
    }

    /**
     * Days past due as of the end of a day.
     *
     * @throws NotYetImplementedException until smss-loan-math#04 ships
     */
    public static DpdResult compute(DpdRequest request) {
        throw new NotYetImplementedException("15.4 days past due", "smss-loan-math#04", "DaysPastDue.compute");
    }
}
