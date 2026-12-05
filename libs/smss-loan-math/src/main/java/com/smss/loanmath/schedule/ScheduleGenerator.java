package com.smss.loanmath.schedule;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * §15.1 schedule generation: entry point. Used by customer-origination (quotes, KFS), loan-servicing (disbursement), migration-service and the DFA port.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 *
 * <p>Only reducing-balance methods exist (BR-MEM-002): {@link ScheduleMethod#ANNUITY} and
 * {@link ScheduleMethod#EQUAL_PRINCIPAL}; there is no flat-rate generator.
 *
 * <p>Rules, in the order they are applied:
 * <ul>
 *   <li>Periodic rate r = R ÷ 12 for {@link PeriodBasis#MONTHLY}, otherwise r = R × periodDays ÷ 365.</li>
 *   <li>Level amount: annuity A = P·r ÷ (1 − (1 + r)^−n) (P ÷ n when r = 0); equal principal P ÷ n.
 *       Either is rounded half-up once, directly to the caller's rounding unit (a rule-engine value).</li>
 *   <li>Interest per instalment = outstanding × r, or for {@link PeriodBasis#ACTUAL_365} outstanding × R ×
 *       actual days since the previous due date (the disbursement date for the first) ÷ 365; posted
 *       half-up to whole shillings.</li>
 *   <li>Principal = A − interest (annuity) or the level principal (equal principal), never below zero
 *       nor above the outstanding balance; the last instalment takes the remaining principal so the
 *       balance closes at exactly zero.</li>
 *   <li>The financed fee per instalment (posted to whole shillings) is a separate component, added to
 *       the instalment but never to interest or principal.</li>
 *   <li>{@link Schedule#instalmentAmount()} is the level interest-plus-principal amount, without the fee:
 *       A for an annuity, the first instalment's interest plus principal for equal principal.</li>
 * </ul>
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#02")
public final class ScheduleGenerator {

    /** Working precision of exact intermediate results; only posted amounts are rounded. */
    private static final MathContext EXACT = MathContext.DECIMAL128;

    private ScheduleGenerator() {
    }

    /**
     * Generates the reducing-balance repayment schedule.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_TERMS} for unusable loan terms,
     *         {@link LoanMathInputException#INVALID_PARAMETER} for a non-positive rounding unit
     */
    public static Schedule generate(ScheduleRequest request) {
        validate(request);
        int n = request.instalments();
        boolean annuity = request.method() == ScheduleMethod.ANNUITY;
        boolean actualDays = request.periodBasis() == PeriodBasis.ACTUAL_365;
        BigDecimal annualRate = request.annualRate().value();
        BigDecimal r = periodicRate(request);
        BigDecimal principal = request.principal().value();
        Amount fee = request.financedFeePerInstalment().roundedToShilling();
        Amount unit = request.roundingUnit().value();

        BigDecimal level = Amount.postedFrom(annuity ? annuityAmount(principal, r, n)
                : principal.divide(BigDecimal.valueOf(n), EXACT), unit).value();

        List<ScheduleLine> lines = new ArrayList<>(n);
        BigDecimal balance = principal;
        LocalDate previous = request.disbursementDate();
        Amount totalInterest = Amount.zero();
        Amount totalFees = Amount.zero();
        Amount totalRepayable = Amount.zero();
        for (int k = 1; k <= n; k++) {
            LocalDate due = request.dueDates().isEmpty() ? null : request.dueDates().get(k - 1);
            BigDecimal exactInterest = actualDays
                    // §15.1 actual/365: outstanding × R × actual days in the period ÷ 365.
                    ? balance.multiply(annualRate).multiply(BigDecimal.valueOf(ChronoUnit.DAYS.between(previous, due)))
                            .divide(AnnualRate.DAYS_PER_YEAR, EXACT)
                    : balance.multiply(r, EXACT);
            Amount interest = Amount.postedFrom(exactInterest);
            BigDecimal target = annuity ? level.subtract(interest.value()) : level;
            BigDecimal principalPart = k == n ? balance : target.max(BigDecimal.ZERO).min(balance);
            balance = balance.subtract(principalPart);
            Amount principalAmount = Amount.of(principalPart);
            Amount instalment = interest.plus(principalAmount).plus(fee);
            lines.add(new ScheduleLine(k, due, interest, principalAmount, fee, instalment, Amount.of(balance)));
            totalInterest = totalInterest.plus(interest);
            totalFees = totalFees.plus(fee);
            totalRepayable = totalRepayable.plus(instalment);
            previous = due;
        }
        ScheduleLine first = lines.getFirst();
        Amount instalmentAmount = annuity ? Amount.of(level) : first.interest().plus(first.principal());
        return new Schedule(instalmentAmount, lines, totalInterest, totalFees, totalRepayable,
                List.of(request.roundingUnit()));
    }

    /** §15.1: r = R ÷ 12 for monthly products, otherwise r = R × d_period ÷ 365. */
    private static BigDecimal periodicRate(ScheduleRequest request) {
        BigDecimal annualRate = request.annualRate().value();
        return request.periodBasis() == PeriodBasis.MONTHLY
                ? annualRate.divide(BigDecimal.valueOf(12), EXACT)
                : annualRate.multiply(BigDecimal.valueOf(request.periodDays())).divide(AnnualRate.DAYS_PER_YEAR, EXACT);
    }

    /** §15.1: A = P·r ÷ (1 − (1 + r)^−n), computed as P·r·(1 + r)^n ÷ ((1 + r)^n − 1); P ÷ n when r = 0. */
    private static BigDecimal annuityAmount(BigDecimal principal, BigDecimal r, int n) {
        if (r.signum() == 0) {
            return principal.divide(BigDecimal.valueOf(n), EXACT);
        }
        BigDecimal growth = BigDecimal.ONE.add(r).pow(n, EXACT);
        return principal.multiply(r).multiply(growth).divide(growth.subtract(BigDecimal.ONE), EXACT);
    }

    private static void validate(ScheduleRequest request) {
        int n = request.instalments();
        if (request.principal().value().signum() <= 0) {
            throw invalid("principal must be positive, was " + request.principal());
        }
        if (n < 1) {
            throw invalid("at least one instalment is required, was " + n);
        }
        if (request.financedFeePerInstalment().value().signum() < 0) {
            throw invalid("financed fee per instalment must not be negative, was " + request.financedFeePerInstalment());
        }
        boolean actualDays = request.periodBasis() == PeriodBasis.ACTUAL_365;
        boolean needsPeriodDays = request.periodBasis() == PeriodBasis.FIXED_DAYS
                || actualDays && request.method() == ScheduleMethod.ANNUITY;
        if (needsPeriodDays && request.periodDays() < 1) {
            throw invalid(request.periodBasis() + " " + request.method() + " needs the product period length in days, was "
                    + request.periodDays());
        }
        List<LocalDate> dueDates = request.dueDates();
        if (!dueDates.isEmpty() && dueDates.size() != n) {
            throw invalid(n + " instalments need " + n + " due dates, got " + dueDates.size());
        }
        if (actualDays) {
            if (request.disbursementDate() == null || dueDates.isEmpty()) {
                throw invalid("ACTUAL_365 needs the disbursement date and a due date per instalment");
            }
            LocalDate previous = request.disbursementDate();
            for (LocalDate due : dueDates) {
                if (!due.isAfter(previous)) {
                    throw invalid("due dates must be strictly after the disbursement date and each other: " + due
                            + " is not after " + previous);
                }
                previous = due;
            }
        }
    }

    private static LoanMathInputException invalid(String message) {
        return new LoanMathInputException(LoanMathInputException.INVALID_TERMS, message);
    }
}
