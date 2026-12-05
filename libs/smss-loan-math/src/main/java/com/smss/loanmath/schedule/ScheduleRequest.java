package com.smss.loanmath.schedule;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;
import java.util.List;

/**
 * §15.1 input: loan terms of a reducing-balance schedule.
 *
 * @param principal principal P
 * @param annualRate nominal annual rate R
 * @param method annuity or equal principal
 * @param periodBasis how the periodic rate is derived
 * @param periodDays product period length in days d_period; required (≥ 1) for FIXED_DAYS and for an
 *        ACTUAL_365 annuity (it sets r = R × d ÷ 365 for the instalment amount), ignored for MONTHLY
 * @param instalments number of instalments n (≥ 1)
 * @param disbursementDate disbursement date; required for ACTUAL_365, otherwise may be null
 * @param dueDates due date of each instalment (size n, strictly increasing after the disbursement date
 *        for ACTUAL_365), or empty when dates are not needed; copied to {@link ScheduleLine#dueDate()}
 * @param financedFeePerInstalment fee financed per instalment, a separate component (zero if none)
 * @param roundingUnit product rounding unit of the level amount (annuity A, or the equal-principal
 *        P ÷ n) ([Default] TZS 100) from the rule engine
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#02")
public record ScheduleRequest(
        Amount principal,
        AnnualRate annualRate,
        ScheduleMethod method,
        PeriodBasis periodBasis,
        int periodDays,
        int instalments,
        LocalDate disbursementDate,
        List<LocalDate> dueDates,
        Amount financedFeePerInstalment,
        RuleValue<Amount> roundingUnit) {

    public ScheduleRequest {
        dueDates = List.copyOf(dueDates);
    }
}
