package com.smss.loanmath.allocation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;
import java.util.List;

/**
 * Allocation input: one payment against one loan's instalments.
 *
 * @param valueDate value date V of the payment (BR-LSV-001): instalments due before V are overdue
 * @param currentDueThrough last due date that counts as current-due (on or after V), for example the
 *        next due date; the caller's servicing policy, not a library default
 * @param payment the payment amount (positive)
 * @param instalments the loan's instalments, any order
 * @param order allocation order from the rule engine (BR-LSV-002 / FR-LSV-020), with rule key and version
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public record AllocationRequest(
        LocalDate valueDate,
        LocalDate currentDueThrough,
        Amount payment,
        List<InstalmentBalance> instalments,
        RuleValue<List<AllocationStep>> order) {

    public AllocationRequest {
        instalments = List.copyOf(instalments);
    }
}
