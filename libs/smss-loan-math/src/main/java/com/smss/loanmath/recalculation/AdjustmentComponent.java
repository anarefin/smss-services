package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/** Component an adjustment applies to. */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#09")
public enum AdjustmentComponent {

    /** Interest accrual. */
    INTEREST_ACCRUED,

    /** Penalty. */
    PENALTY,

    /** Principal due. */
    PRINCIPAL_DUE,

    /** Interest due. */
    INTEREST_DUE,

    /** Fee due. */
    FEE_DUE
}
