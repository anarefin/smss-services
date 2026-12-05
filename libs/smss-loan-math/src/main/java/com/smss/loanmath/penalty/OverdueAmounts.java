package com.smss.loanmath.penalty;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;

/**
 * Overdue amounts of a loan (or of the instalment the caller charges per) at the end of the loan-day,
 * after all same-day receipts. Penalties already charged are deliberately not an input: no penalty
 * is charged on a penalty.
 *
 * @param principal overdue principal
 * @param interest overdue interest
 * @param fees overdue fees (not penalties)
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public record OverdueAmounts(Amount principal, Amount interest, Amount fees) {
}
