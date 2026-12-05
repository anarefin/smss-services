package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * §15.5 input: loans to provision.
 *
 * @param loans loans of one MFI
 * @param provisionRates provision rate per class as a decimal fraction (BR-LSV-007), from the rule engine
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public record ProvisionRequest(
        List<LoanExposure> loans,
        RuleValue<Map<LoanClass, BigDecimal>> provisionRates) {

    public ProvisionRequest {
        loans = List.copyOf(loans);
    }
}
