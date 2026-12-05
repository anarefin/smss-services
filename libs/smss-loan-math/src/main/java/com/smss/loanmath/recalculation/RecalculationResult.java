package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.param.RuleValue;
import java.util.List;

/**
 * §15.3 output: only the differences; loan-servicing reverses and replaces with them.
 *
 * @param recalculated false when V is on or after the last processed date (no adjustments)
 * @param adjustments adjusting entries dated today with value date V
 * @param recomputedDpd DPD per affected day
 * @param parametersUsed the rule values the result was calculated with, for the caller to record rule key and version
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#09")
public record RecalculationResult(
        boolean recalculated,
        List<Adjustment> adjustments,
        List<DayDpd> recomputedDpd,
        List<RuleValue<?>> parametersUsed) {

    public RecalculationResult {
        adjustments = List.copyOf(adjustments);
        recomputedDpd = List.copyOf(recomputedDpd);
        parametersUsed = List.copyOf(parametersUsed);
    }
}
