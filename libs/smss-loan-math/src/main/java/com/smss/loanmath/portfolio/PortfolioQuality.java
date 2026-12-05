package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.NotYetImplementedException;
import com.smss.loanmath.Stability;

/**
 * §15.5 classification, provisioning and portfolio ratios: entry point. Used by loan-servicing (classification), finance (provisioning) and compliance-reporting (PAR).
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public final class PortfolioQuality {

    private PortfolioQuality() {
    }

    /**
     * Class of one loan from its DPD and the caller's bands.
     *
     * @throws NotYetImplementedException until smss-loan-math#05 ships
     */
    public static ClassificationResult classify(ClassificationRequest request) {
        throw new NotYetImplementedException("15.5 classification, provisioning and portfolio ratios", "smss-loan-math#05", "PortfolioQuality.classify");
    }

    /**
     * Required provision per loan and the MFI total.
     *
     * @throws NotYetImplementedException until smss-loan-math#05 ships
     */
    public static ProvisionResult provision(ProvisionRequest request) {
        throw new NotYetImplementedException("15.5 classification, provisioning and portfolio ratios", "smss-loan-math#05", "PortfolioQuality.provision");
    }

    /**
     * Portfolio at risk PAR(x).
     *
     * @throws NotYetImplementedException until smss-loan-math#05 ships
     */
    public static ParResult portfolioAtRisk(ParRequest request) {
        throw new NotYetImplementedException("15.5 classification, provisioning and portfolio ratios", "smss-loan-math#05", "PortfolioQuality.portfolioAtRisk");
    }
}
