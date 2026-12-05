package com.smss.loanmath.schedule;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import java.time.LocalDate;

/**
 * §15.1 output: one instalment of a schedule; amounts are posted amounts (whole shillings).
 *
 * @param number instalment number, from 1
 * @param dueDate due date, or null when the request had no dates
 * @param interest interest component
 * @param principal principal component
 * @param fee financed fee component
 * @param instalment interest + principal + fee
 * @param balanceAfter outstanding principal after this instalment
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#02")
public record ScheduleLine(
        int number,
        LocalDate dueDate,
        Amount interest,
        Amount principal,
        Amount fee,
        Amount instalment,
        Amount balanceAfter) {
}
