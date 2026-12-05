package com.smss.loanmath.penalty;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Late penalty for one loan-day (FR-LSV-011 calculation, decision G7): entry point. Used by
 * loan-servicing (end of day), back-dated recalculation (§15.3) and migration-service history replay.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Grace days, basis, rate and
 * cap are {@code RuleValue}s the caller takes from the rule engine / product version; all four are
 * echoed in {@code parametersUsed()}.
 * <ul>
 *   <li>Within grace ({@code daysLate <= graceDays}) the penalty is zero.</li>
 *   <li>After grace: basis × rate (PER_DAY) or basis × rate ÷ 365 (PER_ANNUM_ACTUAL_365), rounded
 *       half-up once to whole shillings.</li>
 *   <li>Cap: the day's penalty never takes {@code chargedToDate} above the cap; once the cap is reached
 *       the penalty is zero.</li>
 *   <li>The penalty is a separate component; it is never added to fees and never part of a basis.</li>
 *   <li>Whether the agreement states a penalty at all (BR-COL-002), and freezes such as the deceased
 *       flag, are the caller's: do not call when no penalty applies.</li>
 * </ul>
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public final class LatePenalty {

    private LatePenalty() {
    }

    /**
     * Penalty to charge for one loan-day.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_PARAMETER} for a missing or
     *         negative grace, a missing basis, a missing, negative or over-precise rate (more than 6
     *         decimals, beyond NUMERIC(9,6)) or a missing period, a missing or negative cap;
     *         {@link LoanMathInputException#INVALID_TERMS} for a missing date, negative days late, or
     *         missing or negative overdue amounts or penalty charged to date
     */
    public static PenaltyResult charge(PenaltyRequest request) {
        int grace = grace(request.graceDays());
        PenaltyBasis basis = required(request.basis(), "penalty basis").value();
        PenaltyRate rate = rate(request.rate());
        Amount cap = cap(request.cap());
        if (request.date() == null || request.daysLate() < 0) {
            throw terms("a loan-day date and days late >= 0 are required, was " + request.date() + " / " + request.daysLate());
        }
        OverdueAmounts overdue = request.overdue();
        if (overdue == null) {
            throw terms("overdue amounts are required");
        }
        Amount principal = nonNegative(overdue.principal(), "overdue principal");
        Amount interest = nonNegative(overdue.interest(), "overdue interest");
        Amount fees = nonNegative(overdue.fees(), "overdue fees");
        Amount charged = nonNegative(request.chargedToDate(), "penalty charged to date");
        List<RuleValue<?>> used = List.of(request.graceDays(), request.basis(), request.rate(), request.cap());

        Amount basisAmount = switch (basis) {
            case OVERDUE_PRINCIPAL -> principal;
            case OVERDUE_PRINCIPAL_AND_INTEREST -> principal.plus(interest);
            case OVERDUE_PRINCIPAL_INTEREST_AND_FEES -> principal.plus(interest).plus(fees);
        };
        if (request.daysLate() <= grace) {
            return new PenaltyResult(request.date(), basisAmount, Amount.zero(), Amount.zero(), charged, true, false, used);
        }
        BigDecimal exact = basisAmount.value().multiply(rate.value());
        // Rounded once, straight to whole shillings (actual/365 for an annual rate, as §15.2).
        Amount uncapped = rate.period() == PenaltyRatePeriod.PER_DAY
                ? Amount.postedFrom(exact)
                : new Amount(exact.divide(AnnualRate.DAYS_PER_YEAR, 0, RoundingMode.HALF_UP));
        Amount room = cap.minus(charged);
        Amount penalty = uncapped.compareTo(room) <= 0 ? uncapped : room.value().signum() > 0 ? room : Amount.zero();
        return new PenaltyResult(request.date(), basisAmount, uncapped, penalty, charged.plus(penalty), false,
                penalty.compareTo(uncapped) < 0, used);
    }

    private static <T> RuleValue<T> required(RuleValue<T> rule, String what) {
        if (rule == null) {
            throw parameter(what + " is required (rule engine / product value)");
        }
        return rule;
    }

    private static int grace(RuleValue<Integer> rule) {
        int grace = required(rule, "penalty grace days").value();
        if (grace < 0) {
            throw parameter("penalty grace days must not be negative, was " + grace + from(rule));
        }
        return grace;
    }

    private static PenaltyRate rate(RuleValue<PenaltyRate> rule) {
        PenaltyRate rate = required(rule, "penalty rate").value();
        BigDecimal v = rate.value();
        if (v == null || rate.period() == null) {
            throw parameter("penalty rate needs a value and a period" + from(rule));
        }
        // Size first, before any rescaling (as Amount / AnnualRate): 1E999999999 is never materialised.
        if (v.precision() - v.scale() > AnnualRate.PRECISION - AnnualRate.SCALE
                || v.signum() < 0 || v.stripTrailingZeros().scale() > AnnualRate.SCALE) {
            throw parameter("penalty rate must be a non-negative fraction with at most " + AnnualRate.SCALE
                    + " decimals (NUMERIC(9,6)), was " + v.toString() + from(rule));
        }
        return rate;
    }

    private static Amount cap(RuleValue<Amount> rule) {
        Amount cap = required(rule, "penalty cap").value();
        if (cap.value().signum() < 0) {
            throw parameter("penalty cap must not be negative, was " + cap + from(rule));
        }
        return cap;
    }

    private static Amount nonNegative(Amount a, String what) {
        if (a == null || a.value().signum() < 0) {
            throw terms(what + " must be present and not negative, was " + a);
        }
        return a;
    }

    private static String from(RuleValue<?> rule) {
        return " (rule " + rule.ruleKey() + " v" + rule.ruleVersion() + ")";
    }

    private static LoanMathInputException parameter(String message) {
        return new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER, message);
    }

    private static LoanMathInputException terms(String message) {
        return new LoanMathInputException(LoanMathInputException.INVALID_TERMS, message);
    }
}
