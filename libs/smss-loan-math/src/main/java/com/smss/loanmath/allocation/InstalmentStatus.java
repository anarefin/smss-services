package com.smss.loanmath.allocation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/** Status of an instalment after the allocation, first match wins in the order listed. */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public enum InstalmentStatus {

    /** Nothing remains on any component. */
    PAID,

    /** Something remains and the instalment was due before the value date (partly paid or not). */
    OVERDUE,

    /** Something remains, not overdue, and something was paid (before or by this payment). */
    PARTIALLY_PAID,

    /** Something remains, not overdue, nothing paid yet. */
    DUE
}
