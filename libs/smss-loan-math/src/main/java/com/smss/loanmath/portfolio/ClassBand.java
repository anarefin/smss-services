package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/**
 * A DPD band mapping to a class, from the rule engine (never hard-coded).
 *
 * @param loanClass class for this band
 * @param fromDpd lowest DPD in the band, inclusive
 * @param toDpd highest DPD in the band, inclusive, or null for an open upper band
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public record ClassBand(
        LoanClass loanClass,
        int fromDpd,
        Integer toDpd) {
}
