package com.smss.loanmath.allocation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/**
 * Where an instalment stands on the payment's value date V: OVERDUE when due before V, CURRENT when
 * due from V up to the caller's {@code currentDueThrough} date, FUTURE after it.
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public enum DueBucket {

    /** Due date before the value date. */
    OVERDUE,

    /** Due date on or after the value date, up to and including {@code currentDueThrough}. */
    CURRENT,

    /** Due date after {@code currentDueThrough}. */
    FUTURE
}
