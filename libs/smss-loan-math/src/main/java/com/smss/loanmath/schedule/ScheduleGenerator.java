package com.smss.loanmath.schedule;

import com.smss.loanmath.Api;
import com.smss.loanmath.NotYetImplementedException;
import com.smss.loanmath.Stability;

/**
 * §15.1 schedule generation: entry point. Used by customer-origination (quotes, KFS), loan-servicing (disbursement), migration-service and the DFA port.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#02")
public final class ScheduleGenerator {

    private ScheduleGenerator() {
    }

    /**
     * Generates the reducing-balance repayment schedule.
     *
     * @throws NotYetImplementedException until smss-loan-math#02 ships
     */
    public static Schedule generate(ScheduleRequest request) {
        throw new NotYetImplementedException("15.1 schedule generation", "smss-loan-math#02", "ScheduleGenerator.generate");
    }
}
