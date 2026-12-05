package com.smss.loanmath.accrual;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * §15.2 input: one loan-day of interest accrual.
 *
 * @param accrualDate the day accrued (value date)
 * @param outstandingPrincipal outstanding principal at end of the previous day
 * @param annualRate nominal annual rate R
 * @param accruedBefore interest accrued so far for the current instalment, exact at 6 decimals
 * @param postedBefore accrual already posted for the current instalment (whole shillings)
 * @param scheduledInterestDue scheduled interest of the instalment when accrualDate is its due date (true-up), otherwise null
 * @param stop whether accrual is stopped, and why
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#03")
public record AccrualRequest(
        LocalDate accrualDate,
        Amount outstandingPrincipal,
        AnnualRate annualRate,
        BigDecimal accruedBefore,
        Amount postedBefore,
        Amount scheduledInterestDue,
        AccrualStop stop) {
}
