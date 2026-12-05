package com.smss.loanmath.money;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A TZS amount as an exact decimal at stored precision NUMERIC(18,2) (§15 preamble). Construction
 * never rounds: more than 2 decimals or more than 16 integer digits is rejected with
 * {@link LoanMathInputException#INVALID_AMOUNT}. Posted amounts are whole shillings, rounded half-up
 * ({@link #postedFrom(BigDecimal)}, {@link #roundedToShilling()}).
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public record Amount(BigDecimal value) implements Comparable<Amount> {

    /** Stored scale: NUMERIC(18,2). */
    public static final int SCALE = 2;

    /** Stored precision: NUMERIC(18,2). */
    public static final int PRECISION = 18;

    public Amount {
        // Size first, before any rescaling: an input such as 1E999999999 is never materialised.
        if (value.precision() - value.scale() > PRECISION - SCALE || value.scale() > 2 * PRECISION) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_AMOUNT,
                    "amount " + DecimalInput.describe(value) + " exceeds NUMERIC(" + PRECISION + "," + SCALE + ")");
        }
        if (value.stripTrailingZeros().scale() > SCALE) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_AMOUNT,
                    "amount " + DecimalInput.describe(value) + " has more than " + SCALE + " decimals; round it explicitly");
        }
        value = value.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    public static Amount of(BigDecimal value) {
        return new Amount(value);
    }

    public static Amount of(String value) {
        return new Amount(new BigDecimal(value));
    }

    public static Amount of(long shillings) {
        return new Amount(BigDecimal.valueOf(shillings));
    }

    public static Amount zero() {
        return new Amount(BigDecimal.ZERO);
    }

    /** The posted amount for an exact intermediate result (any scale): half-up to whole shillings. */
    public static Amount postedFrom(BigDecimal exact) {
        return new Amount(exact.setScale(0, RoundingMode.HALF_UP));
    }

    /** This amount rounded half-up to whole shillings. */
    public Amount roundedToShilling() {
        return postedFrom(value);
    }

    /**
     * This amount rounded half-up to a multiple of {@code unit}, for example the product rounding unit
     * (TZS 100 [Default]) that the caller takes from the rule engine.
     */
    public Amount roundedHalfUpTo(Amount unit) {
        return postedFrom(value, unit);
    }

    /**
     * The posted amount for an exact intermediate result (any scale), rounded half-up once, directly
     * to a multiple of {@code unit} (never first to shillings, so the value is rounded exactly once).
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_PARAMETER} if the unit is not positive
     */
    public static Amount postedFrom(BigDecimal exact, Amount unit) {
        if (unit.value.signum() <= 0) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "rounding unit must be positive, was " + unit);
        }
        return new Amount(exact.divide(unit.value, 0, RoundingMode.HALF_UP).multiply(unit.value));
    }

    public Amount plus(Amount other) {
        return new Amount(value.add(other.value));
    }

    public Amount minus(Amount other) {
        return new Amount(value.subtract(other.value));
    }

    @Override
    public int compareTo(Amount other) {
        return value.compareTo(other.value);
    }

    /** Plain decimal string with 2 decimals, the JSON form used in the golden vectors, e.g. "184600.00". */
    @Override
    public String toString() {
        return value.toPlainString();
    }
}
