package com.smss.loanmath.penalty;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/**
 * What the late penalty rate is applied to, a product value from the rule engine. Penalties already
 * charged are never part of any basis: the penalty is a separate component from fees.
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public enum PenaltyBasis {

    /** Overdue principal only. */
    OVERDUE_PRINCIPAL,

    /** Overdue principal plus overdue interest. */
    OVERDUE_PRINCIPAL_AND_INTEREST,

    /** Overdue principal, interest and fees (penalties excluded). */
    OVERDUE_PRINCIPAL_INTEREST_AND_FEES
}
