package com.smss.loanmath.allocation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.util.List;

/**
 * Allocation output. {@code allocated + overpayment = payment}; the overpayment is never applied to
 * anything (FR-LSV-023: the caller books it as a customer liability).
 *
 * @param payment the payment
 * @param lines every fill in the order it happened
 * @param instalments per instalment, oldest first: paid and remaining per component, status
 * @param allocated total applied
 * @param overpayment remainder returned to the caller
 * @param parametersUsed the allocation order, for the caller to record rule key and version
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public record AllocationResult(
        Amount payment,
        List<AllocationLine> lines,
        List<InstalmentAllocation> instalments,
        Amount allocated,
        Amount overpayment,
        List<RuleValue<?>> parametersUsed) {

    public AllocationResult {
        lines = List.copyOf(lines);
        instalments = List.copyOf(instalments);
        parametersUsed = List.copyOf(parametersUsed);
    }
}
