package com.smss.loanmath.ear;

import com.smss.loanmath.Api;
import com.smss.loanmath.NotYetImplementedException;
import com.smss.loanmath.Stability;

/**
 * §15.6 effective annual rate: entry point. Used by customer-origination for the KFS and agreement (reg. 39(2)(d)).
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#07")
public final class EffectiveAnnualRate {

    private EffectiveAnnualRate() {
    }

    /**
     * Solves for the periodic internal rate and returns EAR and the nominal equivalent.
     *
     * @throws NotYetImplementedException until smss-loan-math#07 ships
     */
    public static EarResult compute(EarRequest request) {
        throw new NotYetImplementedException("15.6 effective annual rate", "smss-loan-math#07", "EffectiveAnnualRate.compute");
    }
}
