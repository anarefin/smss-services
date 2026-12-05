package com.smss.loanmath.capital;

import com.smss.loanmath.Api;
import com.smss.loanmath.NotYetImplementedException;
import com.smss.loanmath.Stability;

/**
 * §15.8 capital and liquidity: entry point. Used by finance and compliance-reporting.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#10")
public final class CapitalAndLiquidity {

    private CapitalAndLiquidity() {
    }

    /**
     * Liquid assets ratio.
     *
     * @throws NotYetImplementedException until smss-loan-math#10 ships
     */
    public static LiquidityResult liquidAssetsRatio(LiquidityRequest request) {
        throw new NotYetImplementedException("15.8 capital and liquidity", "smss-loan-math#10", "CapitalAndLiquidity.liquidAssetsRatio");
    }

    /**
     * Core capital compared with the minimum.
     *
     * @throws NotYetImplementedException until smss-loan-math#10 ships
     */
    public static CoreCapitalResult coreCapital(CoreCapitalRequest request) {
        throw new NotYetImplementedException("15.8 capital and liquidity", "smss-loan-math#10", "CapitalAndLiquidity.coreCapital");
    }
}
