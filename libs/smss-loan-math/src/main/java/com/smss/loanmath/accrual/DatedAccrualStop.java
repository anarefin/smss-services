package com.smss.loanmath.accrual;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import java.time.LocalDate;

/**
 * Accrual stopped from a date (FR-LSV-010): the loan was classified Loss or written off with effect from
 * {@code effectiveFrom}. Accrual (and the §15.2 true-up) is zero on that day and every day after it.
 *
 * @param reason why accrual stops: {@link AccrualStop#LOSS} or {@link AccrualStop#WRITTEN_OFF}
 * @param effectiveFrom first day without accrual
 */
@Api(stability = Stability.STABLE, since = "0.11.0", ticket = "smss-loan-math#03")
public record DatedAccrualStop(AccrualStop reason, LocalDate effectiveFrom) {

    /**
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_TERMS} for a missing reason or
     *         date, or reason {@link AccrualStop#NONE}
     */
    public DatedAccrualStop {
        if (reason == null || reason == AccrualStop.NONE || effectiveFrom == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "a dated accrual stop needs a reason (LOSS or WRITTEN_OFF) and an effective date, was " + reason
                            + " / " + effectiveFrom);
        }
    }

    /** The stop in force on {@code day}: {@link #reason()} from {@link #effectiveFrom()} on, otherwise NONE. */
    public AccrualStop on(LocalDate day) {
        return day.isBefore(effectiveFrom) ? AccrualStop.NONE : reason;
    }
}
