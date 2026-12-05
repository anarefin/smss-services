package com.smss.loanmath.ear;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;

/**
 * §15.6 input: a borrower cash flow (instalment, fee or premium paid with it).
 *
 * @param period t_k, in periods after payout
 * @param amount CF_k
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#07")
public record CashFlow(
        int period,
        Amount amount) {
}
