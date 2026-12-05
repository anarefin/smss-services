package com.smss.loanmath.accrual;

import com.smss.loanmath.Api;
import com.smss.loanmath.NotYetImplementedException;
import com.smss.loanmath.Stability;

/**
 * §15.2 daily accrual: entry point. Used by the loan-servicing end-of-day job and by back-dated recalculation.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#03")
public final class DailyAccrual {

    private DailyAccrual() {
    }

    /**
     * Accrues one day of interest and returns the amount to post.
     *
     * @throws NotYetImplementedException until smss-loan-math#03 ships
     */
    public static AccrualResult accrue(AccrualRequest request) {
        throw new NotYetImplementedException("15.2 daily accrual", "smss-loan-math#03", "DailyAccrual.accrue");
    }
}
