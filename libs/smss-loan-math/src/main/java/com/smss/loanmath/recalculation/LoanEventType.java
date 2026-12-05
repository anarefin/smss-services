package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/** Kind of a loan history event. */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#09")
public enum LoanEventType {

    /** Disbursement. */
    DISBURSEMENT,

    /** Payment received. */
    PAYMENT,

    /** Fee charged. */
    FEE_CHARGED,

    /** Penalty charged. */
    PENALTY_CHARGED,

    /** Reversal of an earlier event. */
    REVERSAL
}
