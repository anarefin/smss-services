package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import java.time.LocalDate;

/**
 * §15.3 input: the payment being applied with value date V.
 *
 * @param paymentRef caller's payment reference
 * @param valueDate V
 * @param amount payment amount
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#09")
public record BackDatedPayment(
        String paymentRef,
        LocalDate valueDate,
        Amount amount) {
}
