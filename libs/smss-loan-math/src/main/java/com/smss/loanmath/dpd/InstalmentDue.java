package com.smss.loanmath.dpd;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import java.time.LocalDate;

/**
 * §15.4 input: an instalment's due date and what remains unpaid after all same-day receipts.
 *
 * @param number instalment number
 * @param dueDate due date
 * @param unpaid unpaid amount at end of the as-of day
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#04")
public record InstalmentDue(
        int number,
        LocalDate dueDate,
        Amount unpaid) {
}
