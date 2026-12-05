package com.smss.loanmath.allocation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import java.time.LocalDate;

/**
 * Allocation output per instalment.
 *
 * @param number instalment number
 * @param dueDate due date
 * @param bucket overdue, current or future on the value date
 * @param paid paid by this payment, per component
 * @param remaining still unpaid after this payment, per component
 * @param status status after this payment
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public record InstalmentAllocation(
        int number,
        LocalDate dueDate,
        DueBucket bucket,
        ComponentAmounts paid,
        ComponentAmounts remaining,
        InstalmentStatus status) {
}
