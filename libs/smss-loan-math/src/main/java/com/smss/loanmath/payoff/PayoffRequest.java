package com.smss.loanmath.payoff;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import java.time.LocalDate;

/**
 * §15.7 input: settle a loan on date D. No future interest, no early-settlement fee (BR-LSV-003, LC-02).
 *
 * @param payoffDate D, from {@code interestAccruedFrom} up to and including {@code nextDueDate}
 * @param principalOutstanding principal outstanding (overdue principal included)
 * @param annualRate nominal annual rate R
 * @param interestAccruedFrom last due date (or disbursement date) from which interest accrues; not accrued again
 * @param nextDueDate due date of the current instalment
 * @param nextScheduledInterest scheduled interest of the current instalment (due-date consistency with §15.2)
 * @param interestOverdue interest of instalments already fallen due and still unpaid (zero when none); since 0.7.0
 * @param feesDue fees due
 * @param penaltiesDue penalties due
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
        Amount penaltiesDue) {
}
