package com.smss.loanmath.payoff;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.accrual.AccrualRequest;
import com.smss.loanmath.accrual.AccrualResult;
import com.smss.loanmath.accrual.AccrualStop;
import com.smss.loanmath.accrual.DailyAccrual;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * §15.7 payoff quote: entry point. Used by loan-servicing (early settlement, payoff letters) and the DFA port.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. The only rule value it may take is
 * {@code accrueAfterMaturity}; {@code parametersUsed()} echoes it when given and is otherwise empty.
 *
 * <p>Payoff(D) = principal outstanding + interest accrued to D + fees and penalties due, where interest
 * accrued to D = interest already fallen due and unpaid + the §15.2 accrual of the current period:
 * <ul>
 *   <li>The current period's interest is {@link DailyAccrual} run once per day from the day after
 *       {@code interestAccruedFrom} up to and including D (at most up to {@code nextDueDate}) on the principal
 *       outstanding, posted to whole shillings. On the instalment's due date the §15.2 true-up applies, so the
 *       interest equals the instalment's scheduled interest. D on {@code interestAccruedFrom} accrues nothing.</li>
 *   <li>Accrual stop (FR-LSV-010): from {@code accrualStop.effectiveFrom()} on, each day accrues nothing and
 *       the true-up is stopped too; what accrued before the stop stays.</li>
 *   <li>D after {@code nextDueDate} (an overdue, matured loan; {@code nextDueDate} is the maturity date): the
 *       matured instalment's interest as above, then, only when the caller's {@code accrueAfterMaturity} is
 *       true, the §15.2 accrual from the day after maturity up to and including D, accumulated afresh and
 *       posted to whole shillings, added to the interest accrued. {@code accrueAfterMaturity} is required
 *       for such a D: the library holds no post-maturity policy.</li>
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
     *         negative amount, a payoff date before interestAccruedFrom or a next due date that is not after
     *         interestAccruedFrom; {@link LoanMathInputException#INVALID_PARAMETER} for a payoff date after the
     *         next due date without {@code accrueAfterMaturity}
     */
    public static Payoff quote(PayoffRequest request) {
        validate(request);
        LocalDate d = request.payoffDate();
        LocalDate maturity = request.nextDueDate();
        boolean matured = d.isAfter(maturity);
        Amount interest = accrue(request, request.interestAccruedFrom(), matured ? maturity : d);
        if (matured && request.accrueAfterMaturity().value()) {
            interest = interest.plus(accrue(request, maturity, d));
        }
        Amount total = request.principalOutstanding().plus(request.interestOverdue()).plus(interest)
                .plus(request.feesDue()).plus(request.penaltiesDue()).roundedToShilling();
        List<RuleValue<?>> used = request.accrueAfterMaturity() == null ? List.of() : List.of(request.accrueAfterMaturity());
        return new Payoff(d, request.principalOutstanding(), request.interestOverdue(), interest, request.feesDue(),
                request.penaltiesDue(), total, used);
    }

    /** §15.2 accrual from the day after {@code from} up to and including {@code to}; true-up on the next due date. */
    private static Amount accrue(PayoffRequest request, LocalDate from, LocalDate to) {
        BigDecimal accrued = BigDecimal.ZERO;
        Amount interest = Amount.zero();
        for (LocalDate day = from.plusDays(1); !day.isAfter(to); day = day.plusDays(1)) {
            AccrualStop stop = request.accrualStop() == null ? AccrualStop.NONE : request.accrualStop().on(day);
            AccrualResult r = DailyAccrual.accrue(new AccrualRequest(day, request.principalOutstanding(),
                    request.annualRate(), accrued, interest,
                    day.equals(request.nextDueDate()) ? request.nextScheduledInterest() : null, stop));
            accrued = r.accruedAfter();
            interest = r.postedAfter();
        }
        return interest;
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
        if (!r.nextDueDate().isAfter(r.interestAccruedFrom()) || r.payoffDate().isBefore(r.interestAccruedFrom())) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "payoff date must not be before " + r.interestAccruedFrom() + ", and the next due date "
                            + r.nextDueDate() + " must be after the interest-accrued-from date");
        }
        if (r.payoffDate().isAfter(r.nextDueDate()) && r.accrueAfterMaturity() == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "payoff date " + r.payoffDate() + " is after maturity " + r.nextDueDate()
                            + ": accrue-after-maturity is required (rule engine value)");
        }
    }
}
