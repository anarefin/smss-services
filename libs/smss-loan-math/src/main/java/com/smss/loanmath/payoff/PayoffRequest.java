package com.smss.loanmath.payoff;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.accrual.DatedAccrualStop;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;

/**
 * §15.7 input: settle a loan on date D. No future interest, no early-settlement fee (BR-LSV-003, LC-02).
 *
 * @param payoffDate D, on or after {@code interestAccruedFrom}; after {@code nextDueDate} only for a matured
 *        loan, with {@code accrueAfterMaturity}
 * @param principalOutstanding principal outstanding (overdue principal included)
 * @param annualRate nominal annual rate R
 * @param interestAccruedFrom last due date (or disbursement date) from which interest accrues; not accrued again
 * @param nextDueDate due date of the current instalment; when D is after it, the loan's maturity date
 * @param nextScheduledInterest scheduled interest of the current instalment (due-date consistency with §15.2)
 * @param interestOverdue interest of instalments already fallen due and still unpaid (zero when none); since 0.7.0
 * @param feesDue fees due
 * @param penaltiesDue penalties due
 * @param accrualStop accrual stopped from a date (Loss or write-off, FR-LSV-010); null when accrual runs.
 *        Since 0.11.0
 * @param accrueAfterMaturity whether interest accrues after maturity (rule-engine value); required when D is
 *        after {@code nextDueDate}, echoed in {@code parametersUsed()} when given. Since 0.11.0
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#06")
public record PayoffRequest(
        LocalDate payoffDate,
        Amount principalOutstanding,
        AnnualRate annualRate,
        LocalDate interestAccruedFrom,
        LocalDate nextDueDate,
        Amount nextScheduledInterest,
        Amount interestOverdue,
        Amount feesDue,
        Amount penaltiesDue,
        DatedAccrualStop accrualStop,
        RuleValue<Boolean> accrueAfterMaturity) {

    /** The 0.7.0 shape: accrual runs, D from {@code interestAccruedFrom} to {@code nextDueDate}. */
    public PayoffRequest(LocalDate payoffDate, Amount principalOutstanding, AnnualRate annualRate,
            LocalDate interestAccruedFrom, LocalDate nextDueDate, Amount nextScheduledInterest, Amount interestOverdue,
            Amount feesDue, Amount penaltiesDue) {
        this(payoffDate, principalOutstanding, annualRate, interestAccruedFrom, nextDueDate, nextScheduledInterest,
                interestOverdue, feesDue, penaltiesDue, null, null);
    }
}
