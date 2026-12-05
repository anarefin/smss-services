package com.smss.loanmath.ear;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.util.List;

/**
 * §15.6 input: all borrower cash flows against the net amount actually received.
 *
 * @param netAmountReceived P_net: principal less every fee or premium deducted at payout
 * @param cashFlows every borrower cash flow, including mandatory fees and premiums
 * @param periodsPerYear m
 * @param method EAR formula identifier from the rule engine (OI-16)
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#07")
public record EarRequest(
        Amount netAmountReceived,
        List<CashFlow> cashFlows,
        int periodsPerYear,
        RuleValue<String> method) {

    public EarRequest {
        cashFlows = List.copyOf(cashFlows);
    }
}
