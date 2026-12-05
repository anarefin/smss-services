package com.smss.loanmath.allocation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;

/**
 * One fill of the allocation, in the order it happened.
 *
 * @param step the order step
 * @param instalment instalment number
 * @param amount amount applied (positive)
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public record AllocationLine(AllocationStep step, int instalment, Amount amount) {
}
