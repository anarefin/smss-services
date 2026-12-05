package com.smss.loanmath.penalty;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/** The period a {@link PenaltyRate} is stated for. */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public enum PenaltyRatePeriod {

    /** A fraction of the basis charged per day late after grace. */
    PER_DAY,

    /** An annual fraction of the basis; one day's penalty is basis × rate ÷ 365. */
    PER_ANNUM_ACTUAL_365
}
