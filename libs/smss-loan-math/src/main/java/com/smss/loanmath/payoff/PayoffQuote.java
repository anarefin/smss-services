package com.smss.loanmath.payoff;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.accrual.AccrualRequest;
import com.smss.loanmath.accrual.AccrualResult;
import com.smss.loanmath.accrual.AccrualStop;
import com.smss.loanmath.accrual.DailyAccrual;
import com.smss.loanmath.money.Amount;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * §15.7 payoff quote: entry point. Used by loan-servicing (early settlement, payoff letters) and the DFA port.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. The payoff takes no regulatory or
 * [Default] value, so {@code parametersUsed()} is empty.
 *
 * <p>Payoff(D) = principal outstanding + interest accrued to D + fees and penalties due, where interest
 * accrued to D = interest already fallen due and unpaid + the §15.2 accrual of the current period:
 * <ul>
 *   <li>The current period's interest is {@link DailyAccrual} run once per day from the day after
 *       {@code interestAccruedFrom} up to and including D on the principal outstanding, posted to whole
 *       shillings. When D is the instalment's due date the §15.2 true-up applies, so the interest equals the
 *       instalment's scheduled interest. D on {@code interestAccruedFrom} accrues nothing.</li>
 *   <li>No interest after D and no early-settlement fee (BR-LSV-003; LC-02): no such component exists.</li>
 *   <li>Each component is returned separately; the total is their sum rounded half-up to whole shillings.</li>
 * </ul>
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#06")
public final class PayoffQuote {

    private PayoffQuote() {
    }

    /**
     * Amount that fully settles the loan on the payoff date.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_TERMS} for a missing input, a
     *         negative amount, a payoff date outside [interestAccruedFrom, nextDueDate] or a next due date
     *         that is not after interestAccruedFrom
     */
    public static Payoff quote(PayoffRequest request) {
        validate(request);
        LocalDate d = request.payoffDate();
        BigDecimal accrued = BigDecimal.ZERO;
        Amount interest = Amount.zero();
        for (LocalDate day = request.interestAccruedFrom().plusDays(1); !day.isAfter(d); day = day.plusDays(1)) {
            AccrualResult r = DailyAccrual.accrue(new AccrualRequest(day, request.principalOutstanding(),
                    request.annualRate(), accrued, interest,
                    day.equals(request.nextDueDate()) ? request.nextScheduledInterest() : null, AccrualStop.NONE));
            accrued = r.accruedAfter();
            interest = r.postedAfter();
        }
        Amount total = request.principalOutstanding().plus(request.interestOverdue()).plus(interest)
                .plus(request.feesDue()).plus(request.penaltiesDue()).roundedToShilling();
        return new Payoff(d, request.principalOutstanding(), request.interestOverdue(), interest, request.feesDue(),
                request.penaltiesDue(), total, List.of());
    }

    private static void validate(PayoffRequest r) {
        if (r.payoffDate() == null || r.annualRate() == null || r.interestAccruedFrom() == null
                || r.nextDueDate() == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "payoff date, annual rate, interest-accrued-from date and next due date are required");
        }
        for (Amount a : new Amount[] {r.principalOutstanding(), r.nextScheduledInterest(), r.interestOverdue(),
                r.feesDue(), r.penaltiesDue()}) {
            if (a == null || a.value().signum() < 0) {
                throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                        "principal, scheduled interest, overdue interest, fees and penalties must be non-negative amounts");
            }
        }
        if (!r.nextDueDate().isAfter(r.interestAccruedFrom()) || r.payoffDate().isBefore(r.interestAccruedFrom())
                || r.payoffDate().isAfter(r.nextDueDate())) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "payoff date must lie from " + r.interestAccruedFrom() + " to the next due date " + r.nextDueDate()
                            + ", and the next due date must be after the interest-accrued-from date");
        }
    }
}
