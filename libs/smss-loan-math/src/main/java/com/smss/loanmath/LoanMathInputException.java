package com.smss.loanmath;

/**
 * An input the library will not calculate with. {@link #code()} is stable: callers map it to their
 * own problem+json code; the message is for logs only.
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public class LoanMathInputException extends IllegalArgumentException {

    /** Amount with more than 2 decimals or beyond NUMERIC(18,2). */
    public static final String INVALID_AMOUNT = "LOAN_MATH_INVALID_AMOUNT";

    /** Rate with more than 6 decimals, beyond NUMERIC(9,6) or negative. */
    public static final String INVALID_RATE = "LOAN_MATH_INVALID_RATE";

    /** A caller-supplied parameter (rule value) that is missing or out of range. */
    public static final String INVALID_PARAMETER = "LOAN_MATH_INVALID_PARAMETER";

    /**
     * Loan terms the calculation cannot work with, for example a non-positive principal, fewer than
     * one instalment, a missing period length or due dates that are missing, out of order or of the
     * wrong count. Since 0.2.0.
     */
    public static final String INVALID_TERMS = "LOAN_MATH_INVALID_TERMS";

    private static final long serialVersionUID = 1L;

    private final String code;

    public LoanMathInputException(String code, String message) {
        super(message);
        this.code = code;
    }

    /** Stable error code, one of the constants of this class (more are added additively). */
    public String code() {
        return code;
    }
}
