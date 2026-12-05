package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.NotYetImplementedException;
import com.smss.loanmath.Stability;

/**
 * §15.3 back-dated payment recalculation: entry point. Used by loan-servicing when a payment's value date is before the loan's last processed date.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#09")
public final class BackDatedRecalculation {

    private BackDatedRecalculation() {
    }

    /**
     * Rolls back to V, applies the payment, replays to today and returns the differences.
     *
     * @throws NotYetImplementedException until smss-loan-math#09 ships
     */
    public static RecalculationResult recalculate(RecalculationRequest request) {
        throw new NotYetImplementedException("15.3 back-dated payment recalculation", "smss-loan-math#09", "BackDatedRecalculation.recalculate");
    }
}
