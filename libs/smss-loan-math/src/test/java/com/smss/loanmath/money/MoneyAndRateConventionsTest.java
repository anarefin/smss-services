package com.smss.loanmath.money;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.loanmath.LoanMathInputException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * smss-loan-math#01 AC 3 (§15 preamble): money is an exact decimal compatible with NUMERIC(18,2),
 * posted amounts are rounded half-up to whole shillings, rates are annual decimals NUMERIC(9,6).
 */
class MoneyAndRateConventionsTest {

    @Test
    void LM01_amountIsHeldAtStoredPrecisionTwoDecimals() {
        assertEquals(new BigDecimal("184600.00"), Amount.of(184600).value());
        assertEquals(new BigDecimal("1000000.00"), Amount.of("1E+6").value());
        assertEquals(new BigDecimal("0.50"), Amount.of(new BigDecimal("0.5")).value());
        assertEquals(Amount.of("845400"), Amount.of("845400.00"), "same value, same amount");
    }

    @Test
    void LM01_amountRejectsMoreThanTwoDecimalsInsteadOfRoundingSilently() {
        LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> Amount.of("0.005"));
        assertEquals(LoanMathInputException.INVALID_AMOUNT, e.code());
    }

    @Test
    void LM01_amountRejectsValuesBeyondNumeric18_2() {
        assertEquals(new BigDecimal("9999999999999999.99"), Amount.of("9999999999999999.99").value());
        LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> Amount.of("10000000000000000"));
        assertEquals(LoanMathInputException.INVALID_AMOUNT, e.code());
    }

    @Test
    void LM02_oversizedAmountsAndRatesAreRejectedBeforeAnyRescaling() {
        // Security review: 1E999999999 or 1E-999999999 must fail on precision/scale alone, never be expanded.
        for (String bad : new String[] {"1E999999999", "1E-999999999", "1E+17", "1E-37"}) {
            LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> Amount.of(bad), bad);
            assertEquals(LoanMathInputException.INVALID_AMOUNT, e.code(), bad);
            assertTrue(e.getMessage().length() < 120, e.getMessage());
        }
        for (String bad : new String[] {"1E999999999", "1E-999999999", "1E+3", "1E-19"}) {
            LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> AnnualRate.of(bad), bad);
            assertEquals(LoanMathInputException.INVALID_RATE, e.code(), bad);
            assertTrue(e.getMessage().length() < 120, e.getMessage());
        }
        assertEquals(new BigDecimal("1.00"), Amount.of("1.000000000000000000000000000000000000").value(), "scale 36 is still accepted");
    }

    @Test
    void LM02_rejectedInputIsShownInScientificFormAndTruncatedNeverExpanded() {
        LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> Amount.of("1E+20"));
        assertTrue(e.getMessage().contains("1E+20"), e.getMessage());
        String fiftyDigits = "12345678901234567890123456789012345678901234567890";
        e = assertThrows(LoanMathInputException.class, () -> Amount.of(fiftyDigits));
        assertTrue(e.getMessage().contains("...(50 chars)"), e.getMessage());
        assertTrue(!e.getMessage().contains(fiftyDigits), e.getMessage());
        e = assertThrows(LoanMathInputException.class, () -> AnnualRate.of("-0.01"));
        assertTrue(e.getMessage().contains("-0.01"), e.getMessage());
    }

    @Test
    void LM02_postingToAUnitRoundsTheExactValueOnceWithoutRoundingToShillingsFirst() {
        // 184,549.996 → shillings would give 184,550 → 184,600; one rounding gives 184,500.
        assertEquals(Amount.of(184500), Amount.postedFrom(new BigDecimal("184549.996"), Amount.of(100)));
        LoanMathInputException e = assertThrows(LoanMathInputException.class,
                () -> Amount.postedFrom(BigDecimal.ONE, Amount.of(-100)));
        assertEquals(LoanMathInputException.INVALID_PARAMETER, e.code());
    }

    @Test
    void LM01_postedAmountsRoundHalfUpToWholeShillings() {
        assertEquals(Amount.of("25362.00"), Amount.postedFrom(new BigDecimal("25361.500000")));
        assertEquals(Amount.of("25361.00"), Amount.postedFrom(new BigDecimal("25361.499999")));
        assertEquals(Amount.of("-3.00"), Amount.postedFrom(new BigDecimal("-2.5")), "half-up is away from zero");
        assertEquals(Amount.of("184600.00"), Amount.of("184600.49").roundedToShilling());
    }

    @Test
    void LM01_roundingToACallerSuppliedUnitIsHalfUp() {
        // The unit (product rounding unit, default TZS 100 [Default]) is always a caller input.
        assertEquals(Amount.of(184600), Amount.of("184583.00").roundedHalfUpTo(Amount.of(100)));
        assertEquals(Amount.of(184600), Amount.of("184550.00").roundedHalfUpTo(Amount.of(100)));
        assertEquals(Amount.of(184500), Amount.of("184549.99").roundedHalfUpTo(Amount.of(100)));
        assertEquals(Amount.of(184550), Amount.of("184549.80").roundedHalfUpTo(Amount.of(50)));
        LoanMathInputException e = assertThrows(LoanMathInputException.class,
                () -> Amount.of(1).roundedHalfUpTo(Amount.of(0)));
        assertEquals(LoanMathInputException.INVALID_PARAMETER, e.code());
    }

    @Test
    void LM01_amountArithmeticIsExact() {
        Amount a = Amount.of("0.10").plus(Amount.of("0.20"));
        assertEquals(Amount.of("0.30"), a);
        assertEquals(Amount.of("845400.00"), Amount.of(1000000).minus(Amount.of(154600)));
        assertTrue(Amount.of(1).compareTo(Amount.of(2)) < 0);
        assertEquals(0, Amount.zero().value().signum());
        assertEquals("184600.00", Amount.of(184600).toString());
    }

    @Test
    void LM01_rateIsAnAnnualDecimalWithSixPlaces() {
        assertEquals(new BigDecimal("0.360000"), AnnualRate.of("0.36").value());
        assertEquals(new BigDecimal("0.123456"), AnnualRate.of(new BigDecimal("0.123456")).value());
        assertEquals(new BigDecimal("999.999999"), AnnualRate.of("999.999999").value());
        assertEquals("0.360000", AnnualRate.of("0.36").toString());
    }

    @Test
    void LM01_rateRejectsMoreThanSixDecimalsBeyondNumeric9_6OrNegative() {
        for (String bad : new String[] {"0.1234567", "1000", "-0.01"}) {
            LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> AnnualRate.of(bad), bad);
            assertEquals(LoanMathInputException.INVALID_RATE, e.code(), bad);
        }
    }

    @Test
    void LM01_15_actual365DayCountIsOneConstant() {
        // §15.1 / §15.2: actual/365, the single divisor of schedule, accrual and penalty.
        assertEquals(BigDecimal.valueOf(365), AnnualRate.DAYS_PER_YEAR);
    }
}
