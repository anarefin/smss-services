package com.smss.loanmath.schedule;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/** Reducing-balance repayment method (BR-MEM-002: no flat-rate method exists). */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#02")
public enum ScheduleMethod {

    /** Equal instalments A = P·r ÷ (1 − (1 + r)^−n), rounded to the product rounding unit; the last instalment closes the loan. */
    ANNUITY,

    /** Principal P ÷ n each period, interest on the reducing balance. */
    EQUAL_PRINCIPAL
}
