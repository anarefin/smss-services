package com.smss.loanmath.allocation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import java.time.LocalDate;

/**
 * Allocation input: what an instalment still owes before this payment.
 *
 * @param number instalment number (unique in the request)
 * @param dueDate due date
 * @param outstanding unpaid amount per component (penalties charged to this instalment included)
 * @param paidBefore total already paid to the instalment by earlier payments (decides PARTIALLY_PAID)
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public record InstalmentBalance(int number, LocalDate dueDate, ComponentAmounts outstanding, Amount paidBefore) {
}
