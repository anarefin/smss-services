package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import java.time.LocalDate;

/**
 * §15.3 output: recomputed DPD of an affected day.
 *
 * @param date day
 * @param daysPastDue recomputed DPD
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#09")
public record DayDpd(
        LocalDate date,
        int daysPastDue) {
}
