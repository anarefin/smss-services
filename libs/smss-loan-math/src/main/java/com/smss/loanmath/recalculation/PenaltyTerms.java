package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import com.smss.loanmath.penalty.PenaltyBasis;
import com.smss.loanmath.penalty.PenaltyRate;

/**
 * §15.3 input: the late penalty parameters the replay passes to {@code LatePenalty} every day (decision
 * G7). Product / rule-engine values; validated by {@code LatePenalty} and echoed in {@code parametersUsed()}.
 *
 * @param graceDays no penalty while days past due ≤ grace days
 * @param basis what the rate applies to
 * @param rate penalty rate and its period
 * @param cap maximum total penalty of the loan
 */
@Api(stability = Stability.STABLE, since = "0.10.0", ticket = "smss-loan-math#09")
public record PenaltyTerms(
        RuleValue<Integer> graceDays,
        RuleValue<PenaltyBasis> basis,
        RuleValue<PenaltyRate> rate,
        RuleValue<Amount> cap) {
}
