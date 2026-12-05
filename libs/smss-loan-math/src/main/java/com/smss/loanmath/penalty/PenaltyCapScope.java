package com.smss.loanmath.penalty;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/** What the penalty cap limits (product / rule-engine value): the loan's total or each instalment's. */
@Api(stability = Stability.STABLE, since = "0.11.0", ticket = "smss-loan-math#09")
public enum PenaltyCapScope {

    /** The cap limits the total penalty charged on the loan. */
    LOAN,

    /** The cap limits the penalty charged to each instalment. */
    INSTALMENT
}
