package com.smss.loanmath.ear;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.util.List;

/**
 * §15.6 input: all borrower cash flows against the net amount actually received.
 *
 * @param netAmountReceived P_net: principal less every fee or premium deducted at payout
 * @param cashFlows every borrower cash flow, including mandatory fees and premiums paid with
 *        instalments; several flows may share a period and add up
 * @param periodsPerYear m
 * @param method EAR formula identifier from the rule engine (OI-16), for example
 *        {@value EffectiveAnnualRate#SRS_15_6_IRR}
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#07")
public record EarRequest(
        Amount netAmountReceived,
        List<CashFlow> cashFlows,
        int periodsPerYear,
        RuleValue<String> method) {

    public EarRequest {
        cashFlows = List.copyOf(cashFlows);
    }

    /**
     * Builds the request from the loan as disbursed: P_net = principal − Σ charges deducted at payout
     * (every mandatory fee and premium taken from the disbursement). Charges paid with instalments
     * go in {@code cashFlows} in their period. Since 0.5.0.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_TERMS} for a missing
     *         principal or a missing or negative deducted charge
     */
    public static EarRequest forLoan(Amount principal, List<Amount> chargesDeductedAtPayout, List<CashFlow> cashFlows,
            int periodsPerYear, RuleValue<String> method) {
        if (principal == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS, "principal is required");
        }
        Amount net = principal;
        for (Amount charge : chargesDeductedAtPayout) {
            if (charge == null || charge.value().signum() < 0) {
                throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                        "a charge deducted at payout must be present and not negative, was " + charge);
            }
            net = net.minus(charge);
        }
        return new EarRequest(net, cashFlows, periodsPerYear, method);
    }
}
