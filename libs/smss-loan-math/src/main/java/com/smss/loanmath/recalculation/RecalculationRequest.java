package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import com.smss.loanmath.schedule.Schedule;
import java.time.LocalDate;
import java.util.List;

/**
 * §15.3 input: back-dated payment recalculation.
 *
 * @param payment the new payment with value date V
 * @param lastProcessedDate the loan's last processed date
 * @param postingDate today: posting date of every adjustment
 * @param schedule the loan's schedule
 * @param history event history from which state is rolled back to V
 * @param posted posted results from V to the last processed date
 * @param unpaidTolerance τ for DPD
 * @param allocationOrder repayment allocation order from the rule engine
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#09")
public record RecalculationRequest(
        BackDatedPayment payment,
        LocalDate lastProcessedDate,
        LocalDate postingDate,
        Schedule schedule,
        List<LoanEvent> history,
        List<PostedDay> posted,
        RuleValue<Amount> unpaidTolerance,
        RuleValue<List<String>> allocationOrder) {

    public RecalculationRequest {
        history = List.copyOf(history);
        posted = List.copyOf(posted);
    }
}
