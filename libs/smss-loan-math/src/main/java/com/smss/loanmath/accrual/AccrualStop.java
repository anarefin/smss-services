package com.smss.loanmath.accrual;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/** Why accrual is stopped for a loan (FR-LSV-010). */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#03")
public enum AccrualStop {

    /** Accrual runs. */
    NONE,

    /** Loan classified Loss: accrual is zero. */
    LOSS,

    /** Loan written off: accrual is zero. */
    WRITTEN_OFF
}
