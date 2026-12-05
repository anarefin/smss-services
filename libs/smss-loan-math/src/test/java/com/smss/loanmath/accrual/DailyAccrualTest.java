package com.smss.loanmath.accrual;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** smss-loan-math#03, SRS §15.2 daily accrual with due-date true-up. */
class DailyAccrualTest {

    private static final AnnualRate R36 = AnnualRate.of("0.360000");
    private static final LocalDate DAY = LocalDate.of(2027, 1, 16);

    private static AccrualRequest day(Amount outstanding, String accruedBefore, long postedBefore, Amount scheduledDue,
            AccrualStop stop) {
        return new AccrualRequest(DAY, outstanding, R36, new BigDecimal(accruedBefore), Amount.of(postedBefore),
                scheduledDue, stop);
    }

    @Test
    void LM03_15_2_dailyAccrualIsOutstandingTimesRateOver365HeldAt6Decimals() {
        // 1,000,000 × 0.36 ÷ 365 = 986.3013698… → 986.301370
        AccrualResult r = DailyAccrual.accrue(day(Amount.of(1000000), "0", 0, null, AccrualStop.NONE));

        assertEquals(new BigDecimal("986.301370"), r.dailyAccrual());
        assertEquals(new BigDecimal("986.301370"), r.accruedAfter());
        assertEquals(DAY, r.accrualDate());
        assertEquals(AccrualStop.NONE, r.stoppedBecause());
        assertEquals(List.of(), r.parametersUsed());
    }

    @Test
    void LM03_15_2_postedAmountIsHalfUpToWholeShillingsAndTheResidueIsCarriedForward() {
        // Day 1: 986.301370 accrued → post 986 (residue 0.301370 carried).
        AccrualResult d1 = DailyAccrual.accrue(day(Amount.of(1000000), "0", 0, null, AccrualStop.NONE));
        assertEquals(Amount.of(986), d1.postedAmount());
        assertEquals(Amount.zero(), d1.trueUp());
        assertEquals(Amount.of(986), d1.postedAfter());

        // Day 2: 1,972.602740 accrued → round to 1,973, post 987: the carried residue is posted, not lost.
        AccrualResult d2 = DailyAccrual.accrue(day(Amount.of(1000000), d1.accruedAfter().toPlainString(), 986, null,
                AccrualStop.NONE));
        assertEquals(new BigDecimal("1972.602740"), d2.accruedAfter());
        assertEquals(Amount.of(987), d2.postedAmount());
        assertEquals(Amount.of(1973), d2.postedAfter());

        // Half-up at exactly .5: 0.500000 accrued → post 1.
        AccrualResult half = DailyAccrual.accrue(new AccrualRequest(DAY, Amount.of(365), AnnualRate.of("0.000500"),
                new BigDecimal("0.317500"), Amount.zero(), null, AccrualStop.NONE));
        assertEquals(new BigDecimal("0.000500"), half.dailyAccrual());
        assertEquals(new BigDecimal("0.318000"), half.accruedAfter());
        assertEquals(Amount.zero(), half.postedAmount());
        AccrualResult halfUp = DailyAccrual.accrue(new AccrualRequest(DAY, Amount.of(365), AnnualRate.of("0.500000"),
                new BigDecimal("0"), Amount.zero(), null, AccrualStop.NONE));
        assertEquals(new BigDecimal("0.500000"), halfUp.dailyAccrual());
        assertEquals(Amount.of(1), halfUp.postedAmount());
    }

    /**
     * Given a loan from TV-SCH-01 (disbursed 2027-01-15, monthly due dates on the 15th, paid as scheduled),
     * when accruals are run day by day up to the due date of instalment k, then cumulative posted accrued
     * interest at that due date equals the scheduled interest of instalment k exactly.
     */
    @Test
    void LM03_15_2_TV_SCH_01_accruedInterestAtEachDueDateEqualsScheduledInterest() {
        long[] balanceBefore = {1000000, 845400, 686162, 522147, 353211, 179207};
        long[] scheduledInterest = {30000, 25362, 20585, 15664, 10596, 5376};
        // Accrued at 6 decimals over 31, 28, 31, 30, 31, 30 days; independently computed (Python decimal, half-up).
        long[] postedBeforeTrueUp = {30575, 23347, 20980, 15450, 10800, 5303};
        long[] trueUp = {-575, 2015, -395, 214, -204, 73};
        LocalDate previous = LocalDate.of(2027, 1, 15);
        for (int k = 0; k < 6; k++) {
            LocalDate due = previous.plusMonths(1);
            BigDecimal accrued = BigDecimal.ZERO;
            Amount posted = Amount.zero();
            AccrualResult last = null;
            for (LocalDate d = previous.plusDays(1); !d.isAfter(due); d = d.plusDays(1)) {
                last = DailyAccrual.accrue(new AccrualRequest(d, Amount.of(balanceBefore[k]), R36, accrued, posted,
                        d.equals(due) ? Amount.of(scheduledInterest[k]) : null, AccrualStop.NONE));
                if (!d.equals(due)) {
                    assertEquals(Amount.zero(), last.trueUp(), d.toString());
                }
                accrued = last.accruedAfter();
                posted = last.postedAfter();
            }
            String at = "instalment " + (k + 1);
            assertEquals(due, last.accrualDate(), at);
            assertEquals(Amount.of(postedBeforeTrueUp[k]), last.postedAfter().minus(last.trueUp()), at);
            assertEquals(Amount.of(trueUp[k]), last.trueUp(), at);
            assertEquals(Amount.of(scheduledInterest[k]), last.postedAfter(), at);
            previous = due;
        }
    }

    @ParameterizedTest
    @EnumSource(value = AccrualStop.class, names = {"LOSS", "WRITTEN_OFF"})
    void LM03_FR_LSV_010_accrualIsZeroWhenLossOrWrittenOffAndTheResultStatesWhy(AccrualStop stop) {
        AccrualResult r = DailyAccrual.accrue(day(Amount.of(1000000), "5000.123456", 5000, Amount.of(30000), stop));

        assertEquals(new BigDecimal("0.000000"), r.dailyAccrual());
        assertEquals(new BigDecimal("5000.123456"), r.accruedAfter());
        assertEquals(Amount.zero(), r.postedAmount());
        assertEquals(Amount.zero(), r.trueUp());
        assertEquals(Amount.of(5000), r.postedAfter());
        assertEquals(stop, r.stoppedBecause());
    }

    static Stream<AccrualRequest> missingTerms() {
        Amount p = Amount.of(1000);
        BigDecimal z = BigDecimal.ZERO;
        Amount zero = Amount.zero();
        return Stream.of(
                new AccrualRequest(null, p, R36, z, zero, null, AccrualStop.NONE),
                new AccrualRequest(DAY, null, R36, z, zero, null, AccrualStop.NONE),
                new AccrualRequest(DAY, p, null, z, zero, null, AccrualStop.NONE),
                new AccrualRequest(DAY, p, R36, z, null, null, AccrualStop.NONE),
                new AccrualRequest(DAY, p, R36, z, zero, null, null),
                new AccrualRequest(DAY, Amount.of(-1), R36, z, zero, null, AccrualStop.NONE));
    }

    @ParameterizedTest
    @MethodSource("missingTerms")
    void LM03_unusableTermsAreRejected(AccrualRequest request) {
        LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> DailyAccrual.accrue(request));
        assertEquals(LoanMathInputException.INVALID_TERMS, e.code());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-0.000001", "0.0000001", "1E16", "12345678901234567"})
    void LM03_accruedBeforeMustBeNonNegativeWithin6DecimalsAndNumericSize(String accrued) {
        AccrualRequest request = new AccrualRequest(DAY, Amount.of(1000), R36,
                accrued == null ? null : new BigDecimal(accrued), Amount.zero(), null, AccrualStop.NONE);
        LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> DailyAccrual.accrue(request));
        assertEquals(LoanMathInputException.INVALID_AMOUNT, e.code());
    }

    @Test
    void LM03_accruedBeforeWithTrailingZerosBeyond6DecimalsIsAccepted() {
        AccrualResult r = DailyAccrual.accrue(new AccrualRequest(DAY, Amount.zero(), R36,
                new BigDecimal("1.50000000"), Amount.of(2), null, AccrualStop.NONE));
        assertEquals(new BigDecimal("1.500000"), r.accruedAfter());
        assertEquals(Amount.zero(), r.postedAmount());
    }
}
