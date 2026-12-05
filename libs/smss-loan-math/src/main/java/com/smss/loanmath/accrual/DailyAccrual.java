package com.smss.loanmath.accrual;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * §15.2 daily accrual: entry point. Used by the loan-servicing end-of-day job and by back-dated recalculation.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}; daily accrual uses none (the rate is the loan's own term), so the list is empty.
 *
 * <p>Rules, in the order they are applied (the caller calls once per loan-day, the due date included,
 * and starts each instalment with {@code accruedBefore} 0 and {@code postedBefore} 0):
 * <ul>
 *   <li>Accrual stopped ({@link AccrualStop#LOSS} or {@link AccrualStop#WRITTEN_OFF}, FR-LSV-010): the
 *       day's accrual, posted amount and true-up are zero, the totals are carried unchanged and
 *       {@code stoppedBecause} states why.</li>
 *   <li>Daily accrual = outstanding principal × R ÷ 365, rounded half-up to 6 decimals; accrued interest
 *       is kept at 6 decimals ({@code accruedAfter = accruedBefore + dailyAccrual}).</li>
 *   <li>Posted amount = accruedAfter rounded half-up to whole shillings − postedBefore: the unposted
 *       residue below a shilling is carried forward in {@code accruedAfter}, never lost.</li>
 *   <li>On the instalment's due date (the caller passes {@code scheduledInterestDue}) the true-up =
 *       scheduled interest − postedBefore − posted amount (may be negative), so posted interest at the
 *       due date equals the instalment's scheduled interest exactly. On other days it is zero.</li>
 * </ul>
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#03")
public final class DailyAccrual {

    private DailyAccrual() {
    }

    /**
     * Accrues one day of interest and returns the amount to post.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_TERMS} for a missing date, rate,
     *         stop or posted total, or a negative outstanding principal;
     *         {@link LoanMathInputException#INVALID_AMOUNT} for an accrued-so-far amount that is missing,
     *         negative, oversized or has more than 6 decimals
     */
    public static AccrualResult accrue(AccrualRequest request) {
        validate(request);
        BigDecimal accruedBefore = request.accruedBefore().setScale(6, RoundingMode.UNNECESSARY);
        Amount postedBefore = request.postedBefore();
        if (request.stop() != AccrualStop.NONE) {
            return new AccrualResult(request.accrualDate(), BigDecimal.ZERO.setScale(6), accruedBefore,
                    Amount.zero(), Amount.zero(), postedBefore, request.stop(), List.of());
        }
        BigDecimal daily = request.outstandingPrincipal().value().multiply(request.annualRate().value())
                // §15.2: outstanding × R ÷ 365, kept at 6 decimal places per loan.
                .divide(AnnualRate.DAYS_PER_YEAR, 6, RoundingMode.HALF_UP);
        BigDecimal accruedAfter = accruedBefore.add(daily);
        Amount posted = Amount.postedFrom(accruedAfter).minus(postedBefore);
        Amount trueUp = request.scheduledInterestDue() == null
                ? Amount.zero()
                : request.scheduledInterestDue().minus(postedBefore).minus(posted);
        return new AccrualResult(request.accrualDate(), daily, accruedAfter, posted, trueUp,
                postedBefore.plus(posted).plus(trueUp), AccrualStop.NONE, List.of());
    }

    private static void validate(AccrualRequest request) {
        if (request.accrualDate() == null || request.outstandingPrincipal() == null || request.annualRate() == null
                || request.postedBefore() == null || request.stop() == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "accrual date, outstanding principal, annual rate, posted-before total and stop are required");
        }
        if (request.outstandingPrincipal().value().signum() < 0) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "outstanding principal must not be negative, was " + request.outstandingPrincipal());
        }
        BigDecimal accrued = request.accruedBefore();
        if (accrued == null || accrued.signum() < 0 || accrued.precision() - accrued.scale() > Amount.PRECISION - Amount.SCALE
                || accrued.stripTrailingZeros().scale() > 6) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_AMOUNT,
                    "accrued-before must be a non-negative amount with at most 6"
                            + " decimals within NUMERIC(" + Amount.PRECISION + "," + Amount.SCALE + ") integer digits");
        }
    }
}
