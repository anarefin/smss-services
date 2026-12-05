package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import com.smss.loanmath.penalty.PenaltyBasis;
import com.smss.loanmath.penalty.PenaltyCapScope;
import com.smss.loanmath.penalty.PenaltyRate;

/**
 * §15.3 input: the late penalty parameters the replay passes to {@code LatePenalty} every day (decision
 * G7). Product / rule-engine values; validated by {@code LatePenalty} (the cap scope by the replay) and
 * echoed in {@code parametersUsed()}.
 *
 * @param graceDays no penalty while days past due ≤ grace days
 * @param basis what the rate applies to
 * @param rate penalty rate and its period
 * @param cap maximum total penalty within {@code capScope}
 * @param capScope what the cap limits: the loan's total or each instalment's; required, since 0.11.0
 */
@Api(stability = Stability.STABLE, since = "0.10.0", ticket = "smss-loan-math#09")
public record PenaltyTerms(
        RuleValue<Integer> graceDays,
        RuleValue<PenaltyBasis> basis,
        RuleValue<PenaltyRate> rate,
        RuleValue<Amount> cap,
        RuleValue<PenaltyCapScope> capScope) {

    /**
     * The 0.10.0 shape, kept for source and binary compatibility. It carries no cap scope, which is
     * required since 0.11.0: a recalculation with these terms fails with {@code LOAN_MATH_INVALID_PARAMETER}.
     *
     * @deprecated since 0.11.0; pass the cap scope from the product / rule engine
     */
    @Deprecated(since = "0.11.0")
    public PenaltyTerms(RuleValue<Integer> graceDays, RuleValue<PenaltyBasis> basis, RuleValue<PenaltyRate> rate,
            RuleValue<Amount> cap) {
        this(graceDays, basis, rate, cap, null);
    }
}
