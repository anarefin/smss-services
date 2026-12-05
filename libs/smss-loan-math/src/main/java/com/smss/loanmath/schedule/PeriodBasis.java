package com.smss.loanmath.schedule;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/** How the periodic rate r is derived from the annual rate R. */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#02")
public enum PeriodBasis {

    /** Monthly products: r = R ÷ 12. */
    MONTHLY,

    /** r = R × periodDays ÷ 365. */
    FIXED_DAYS,

    /** Interest per period = outstanding × R × actual days in the period ÷ 365 (needs disbursement and due dates). */
    ACTUAL_365
}
