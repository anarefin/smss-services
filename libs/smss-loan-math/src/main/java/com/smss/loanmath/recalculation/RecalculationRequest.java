package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.accrual.AccrualStop;
import com.smss.loanmath.accrual.DatedAccrualStop;
import com.smss.loanmath.allocation.AllocationStep;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import com.smss.loanmath.schedule.Schedule;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * §15.3 input: back-dated payment recalculation.
 *
 * @param payment the new payment with value date V
 * @param lastProcessedDate the loan's last processed date (last end of day run)
 * @param postingDate today: posting date of every adjustment (on or after the last processed date)
 * @param accountingPeriod the open accounting period the adjustments are booked in (from finance);
 *        kept apart from the value date and the posting date
 * @param annualRate the loan's nominal annual rate R (§15.2 accrual)
 * @param accrualStop whether accrual is stopped for the loan (FR-LSV-010), applied to every replayed day
 * @param schedule the loan's schedule: due dates (strictly increasing, after the disbursement) and the
 *        interest, principal and financed fee of each instalment
 * @param history the loan's event history up to the last processed date, net of reversed events: exactly
 *        one DISBURSEMENT (its amount is the schedule's principal), PAYMENTs, FEE_CHARGEDs and the
 *        PENALTY_CHARGEDs before V. Penalties charged from V on are taken from {@code posted}.
 * @param posted what end of day posted for each day from V to the last processed date, one entry per day
 * @param unpaidTolerance τ for DPD (§15.4) from the rule engine
 * @param penalty penalty grace days, basis, rate, cap and cap scope from the product / rule engine; null
 *        when the agreement states no penalty (BR-COL-002)
 * @param allocationOrder repayment allocation order from the rule engine (BR-LSV-002 / FR-LSV-020)
 * @param accrualStoppedFrom accrual stopped from a date (the loan turned Loss or was written off during the
 *        replay), on top of {@code accrualStop}; null when none. Since 0.11.0
 * @param accrueAfterMaturity whether interest accrues after the last due date (rule-engine value); required.
 *        Since 0.11.0
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#09")
public record RecalculationRequest(
        BackDatedPayment payment,
        LocalDate lastProcessedDate,
        LocalDate postingDate,
        YearMonth accountingPeriod,
        AnnualRate annualRate,
        AccrualStop accrualStop,
        Schedule schedule,
        List<LoanEvent> history,
        List<PostedDay> posted,
        RuleValue<Amount> unpaidTolerance,
        PenaltyTerms penalty,
        RuleValue<List<AllocationStep>> allocationOrder,
        DatedAccrualStop accrualStoppedFrom,
        RuleValue<Boolean> accrueAfterMaturity) {

    public RecalculationRequest {
        history = List.copyOf(history);
        posted = List.copyOf(posted);
    }

    /**
     * The 0.10.0 shape, kept for source and binary compatibility. It carries no {@code accrueAfterMaturity},
     * which is required since 0.11.0: recalculating it fails with {@code LOAN_MATH_INVALID_PARAMETER}.
     *
     * @deprecated since 0.11.0; pass {@code accrueAfterMaturity} from the rule engine
     */
    @Deprecated(since = "0.11.0")
    public RecalculationRequest(BackDatedPayment payment, LocalDate lastProcessedDate, LocalDate postingDate,
            YearMonth accountingPeriod, AnnualRate annualRate, AccrualStop accrualStop, Schedule schedule,
            List<LoanEvent> history, List<PostedDay> posted, RuleValue<Amount> unpaidTolerance, PenaltyTerms penalty,
            RuleValue<List<AllocationStep>> allocationOrder) {
        this(payment, lastProcessedDate, postingDate, accountingPeriod, annualRate, accrualStop, schedule, history, posted,
                unpaidTolerance, penalty, allocationOrder, null, null);
    }
}
