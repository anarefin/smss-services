package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import java.time.LocalDate;

/**
 * §15.3 input: one entry of the loan's event history (roll-back source).
 *
 * @param valueDate value date
 * @param type event kind
 * @param amount amount
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#09")
public record LoanEvent(
        LocalDate valueDate,
        LoanEventType type,
        Amount amount) {
}
