package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/**
 * Kind of a loan history event. The history is passed net of reversals: an event that was reversed
 * under maker-checker is left out, together with its reversal.
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#09")
public enum LoanEventType {

    /** Disbursement: the replay starts on its value date. Exactly one. */
    DISBURSEMENT,

    /** Payment received, allocated on its value date with the request's allocation order. */
    PAYMENT,

    /** Fee charged to the instalment next due on or after its value date (the last one after maturity). */
    FEE_CHARGED,

    /** Penalty charged before V; from V on the replay recomputes penalties and these entries are ignored. */
    PENALTY_CHARGED
}
