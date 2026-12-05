package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/** Loan classification (BR-LSV-006 / BR-LSV-008); the DPD bands are caller parameters. */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public enum LoanClass {

    /** Current. */
    CURRENT,

    /** Especially mentioned. */
    ESPECIALLY_MENTIONED,

    /** Substandard. */
    SUBSTANDARD,

    /** Doubtful. */
    DOUBTFUL,

    /** Loss. */
    LOSS
}
