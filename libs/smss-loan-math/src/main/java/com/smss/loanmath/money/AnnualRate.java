package com.smss.loanmath.money;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A nominal annual rate as an exact decimal fraction at NUMERIC(9,6) (§15 preamble): 36 % is
 * {@code 0.360000}. More than 6 decimals, more than 3 integer digits or a negative value is rejected
 * with {@link LoanMathInputException#INVALID_RATE}; nothing is rounded silently.
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public record AnnualRate(BigDecimal value) {

    /** Stored scale: NUMERIC(9,6). */
    public static final int SCALE = 6;

    /** Stored precision: NUMERIC(9,6). */
    public static final int PRECISION = 9;

    /**
     * Day count of the actual/365 convention (§15.1 actual/365 schedules, §15.2 daily accrual R ÷ 365,
     * annual penalty rates): the one divisor every calculation uses. Since 0.11.0.
     */
    public static final BigDecimal DAYS_PER_YEAR = BigDecimal.valueOf(365);

    public AnnualRate {
        // Size first, before any rescaling: an input such as 1E999999999 is never materialised.
        if (value.precision() - value.scale() > PRECISION - SCALE || value.scale() > 2 * PRECISION) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_RATE,
                    "rate " + DecimalInput.describe(value) + " exceeds NUMERIC(" + PRECISION + "," + SCALE + ")");
        }
        if (value.signum() < 0 || value.stripTrailingZeros().scale() > SCALE) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_RATE,
                    "rate " + DecimalInput.describe(value) + " must be a non-negative annual decimal with at most " + SCALE + " decimals");
        }
        value = value.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    public static AnnualRate of(BigDecimal value) {
        return new AnnualRate(value);
    }

    public static AnnualRate of(String value) {
        return new AnnualRate(new BigDecimal(value));
    }

    /** Plain decimal string with 6 decimals, e.g. "0.360000". */
    @Override
    public String toString() {
        return value.toPlainString();
    }
}
