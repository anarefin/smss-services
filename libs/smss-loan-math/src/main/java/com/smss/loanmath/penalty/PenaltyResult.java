package com.smss.loanmath.penalty;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;
import java.util.List;

/**
 * Late penalty for one loan-day. The penalty is its own component (PENALTIES), never added to fees.
 *
 * @param date the loan-day
 * @param basisAmount the overdue amount the rate applies to
 * @param uncappedPenalty basis × daily rate, half-up to whole shillings (0 within grace)
 * @param penalty penalty to charge for the day: the uncapped penalty limited to what the cap leaves
 * @param chargedAfter {@code chargedToDate + penalty}
 * @param withinGrace true when {@code daysLate <= graceDays} (nothing charged)
 * @param capped true when the cap reduced the day's penalty
 * @param parametersUsed grace days, basis, rate and cap, for the caller to record rule key and version
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public record PenaltyResult(
        LocalDate date,
        Amount basisAmount,
        Amount uncappedPenalty,
        Amount penalty,
        Amount chargedAfter,
        boolean withinGrace,
        boolean capped,
        List<RuleValue<?>> parametersUsed) {

    public PenaltyResult {
        parametersUsed = List.copyOf(parametersUsed);
    }
}
