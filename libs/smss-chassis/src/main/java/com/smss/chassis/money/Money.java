package com.smss.chassis.money;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * An amount of Tanzanian shillings with exactly two decimals, stored as NUMERIC(18,2) and carried in
 * JSON as a two-decimal string ("184600.00"). There is no way to build one from {@code double} or
 * {@code float}; every operation that could change the scale takes an explicit {@link RoundingMode}.
 * A value that would not fit NUMERIC(18,2) (more than 16 integer digits) is refused with
 * {@link ArithmeticException} by every factory and operation, so nothing is truncated on the way to the
 * database. JPA: {@link MoneyConverter} (auto-applied). JSON: {@code com.smss.chassis.json.SmssJsonModule}.
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#07")
public final class Money implements Comparable<Money> {

    /** ISO 4217 code of every Money value in this edition. */
    public static final String CURRENCY = "TZS";

    /** Decimal places of every Money value (NUMERIC(18,2)). */
    public static final int SCALE = 2;

    /** Total digits of every Money value (NUMERIC(18,2)): at most 16 before the decimal point. */
    public static final int PRECISION = 18;

    private static final int INTEGER_DIGITS = PRECISION - SCALE;

    /** Longest text {@link #parse} reads: sign, 16 integer digits, point, 2 decimals. */
    private static final int MAX_TEXT_LENGTH = 1 + INTEGER_DIGITS + 1 + SCALE;

    /** Plain decimal, ASCII digits only, no exponent, no grouping, no sign other than a leading minus. */
    private static final Pattern PLAIN_DECIMAL = Pattern.compile("-?([0-9]+)(?:\\.([0-9]+))?");

    /**
     * Largest scale accepted on an input amount, factor or divisor. With at most 16 integer digits this
     * bounds every operand to a scale in [-15, 32], so no hostile operand such as 1E-999999999 is ever
     * rescaled or multiplied.
     */
    private static final int MAX_OPERAND_SCALE = 32;

    private static final Money ZERO = new Money(BigDecimal.ZERO.setScale(SCALE));

    private final BigDecimal amount;

    private Money(BigDecimal amount) {
        if (amount.precision() > PRECISION) {
            throw new ArithmeticException("Money overflow: precision " + amount.precision() + ", scale "
                    + amount.scale() + " does not fit NUMERIC(18,2)");
        }
        this.amount = amount;
    }

    /**
     * Refuses, before any scaling, an operand with more than 16 integer digits or more than
     * {@value #MAX_OPERAND_SCALE} decimals. Only precision and scale are read, never the digits.
     */
    private static BigDecimal bounded(BigDecimal operand, String name) {
        Objects.requireNonNull(operand, name);
        if (operand.scale() > MAX_OPERAND_SCALE || operand.precision() - operand.scale() > INTEGER_DIGITS) {
            throw new ArithmeticException("Money operand " + name + " out of range: precision " + operand.precision()
                    + ", scale " + operand.scale() + " (at most " + INTEGER_DIGITS + " integer digits and "
                    + MAX_OPERAND_SCALE + " decimals)");
        }
        return operand;
    }

    /**
     * Exact conversion; throws {@link ArithmeticException} if {@code amount} has more than two decimals or
     * more than 16 integer digits.
     */
    public static Money of(BigDecimal amount) {
        return new Money(bounded(amount, "amount").setScale(SCALE, RoundingMode.UNNECESSARY));
    }

    /**
     * Conversion that rounds to two decimals with the given mode. {@code amount} must have at most 16
     * integer digits and {@value #MAX_OPERAND_SCALE} decimals ({@link ArithmeticException} otherwise).
     */
    public static Money of(BigDecimal amount, RoundingMode rounding) {
        bounded(amount, "amount");
        Objects.requireNonNull(rounding, "rounding");
        return new Money(amount.setScale(SCALE, rounding));
    }

    /**
     * Parses a plain decimal string such as "184600.00" or "-0.5". The text is checked before any
     * {@link BigDecimal} is built: exponents ("1e9"), grouping, a plus sign, whitespace, non-ASCII digits
     * and text longer than {@value #MAX_TEXT_LENGTH} characters throw {@link NumberFormatException};
     * more than two decimals or more than 16 integer digits throw {@link ArithmeticException}.
     */
    public static Money parse(String amount) {
        Objects.requireNonNull(amount, "amount");
        if (amount.length() > MAX_TEXT_LENGTH) {
            throw new NumberFormatException("money text longer than " + MAX_TEXT_LENGTH + " characters");
        }
        var m = PLAIN_DECIMAL.matcher(amount);
        if (!m.matches()) {
            throw new NumberFormatException("money must be a plain decimal such as 184600.00");
        }
        if (m.group(1).length() > INTEGER_DIGITS) {
            throw new ArithmeticException("Money overflow: more than " + INTEGER_DIGITS + " integer digits");
        }
        if (m.group(2) != null && m.group(2).length() > SCALE) {
            throw new ArithmeticException("money has more than " + SCALE + " decimals");
        }
        return of(new BigDecimal(amount));
    }

    public static Money zero() {
        return ZERO;
    }

    public BigDecimal amount() {
        return amount;
    }

    public Money plus(Money other) {
        return new Money(amount.add(other.amount));
    }

    public Money minus(Money other) {
        return new Money(amount.subtract(other.amount));
    }

    public Money negate() {
        return new Money(amount.negate());
    }

    /** Multiplies by a factor (rate, quantity) and rounds the product to two decimals with {@code rounding}; the factor is bounded like {@link #of(BigDecimal, RoundingMode)}. */
    public Money multiply(BigDecimal factor, RoundingMode rounding) {
        bounded(factor, "factor");
        Objects.requireNonNull(rounding, "rounding");
        return new Money(amount.multiply(factor).setScale(SCALE, rounding));
    }

    /** Divides by {@code divisor} (instalments, shares) and rounds the quotient to two decimals with {@code rounding}; the divisor is bounded like {@link #of(BigDecimal, RoundingMode)}. */
    public Money divide(BigDecimal divisor, RoundingMode rounding) {
        bounded(divisor, "divisor");
        Objects.requireNonNull(rounding, "rounding");
        return new Money(amount.divide(divisor, SCALE, rounding));
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    @Override
    public int compareTo(Money other) {
        return amount.compareTo(other.amount);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Money m && amount.equals(m.amount);
    }

    @Override
    public int hashCode() {
        return amount.hashCode();
    }

    /** Plain two-decimal string, the wire format of §18.1: "184600.00". */
    @Override
    public String toString() {
        return amount.toPlainString();
    }
}
