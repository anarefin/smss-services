package com.smss.loanmath.capital;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;

/**
 * §15.8 input: core capital components and the minimum (BR-FIN-002).
 *
 * @param paidUpShareCapital paid-up share capital
 * @param capitalGrants capital grants
 * @param reserves reserves
 * @param retainedEarnings retained earnings incl. current-year profit or loss (may be negative; the other components may not)
 * @param minimumCapital minimum core capital for the MFI from the rule engine (BR-FIN-002)
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#10")
public record CoreCapitalRequest(
        Amount paidUpShareCapital,
        Amount capitalGrants,
        Amount reserves,
        Amount retainedEarnings,
        RuleValue<Amount> minimumCapital) {
}
