package com.smss.loanmath.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * smss-loan-math#02 (§15.1): reducing-balance schedule generation. Expected values come from the
 * SRS worked example (TV-SCH-01) or from an independent calculation, never from the library.
 */
class ScheduleGeneratorTest {

    private static final RuleValue<Amount> UNIT_100 = RuleValue.of("product.rounding_unit", "3", Amount.of(100));

    private static ScheduleRequest monthlyAnnuity(long principal, String rate, int n, Amount fee, RuleValue<Amount> unit) {
        return new ScheduleRequest(Amount.of(principal), AnnualRate.of(rate), ScheduleMethod.ANNUITY, PeriodBasis.MONTHLY,
                0, n, null, List.of(), fee, unit);
    }

    /** Rows as {interest, principal, fee, instalment, balanceAfter}. */
    private static void assertRows(long[][] rows, Schedule s) {
        assertEquals(rows.length, s.lines().size(), "number of instalments");
        for (int i = 0; i < rows.length; i++) {
            ScheduleLine l = s.lines().get(i);
            String at = "instalment " + (i + 1);
            assertEquals(i + 1, l.number(), at);
            assertEquals(Amount.of(rows[i][0]), l.interest(), at + " interest");
            assertEquals(Amount.of(rows[i][1]), l.principal(), at + " principal");
            assertEquals(Amount.of(rows[i][2]), l.fee(), at + " fee");
            assertEquals(Amount.of(rows[i][3]), l.instalment(), at + " instalment");
            assertEquals(Amount.of(rows[i][4]), l.balanceAfter(), at + " balance after");
        }
    }

    @Test
    void TV_SCH_01_annuityMonthlyMatchesTheSrsWorkedExampleToTheShilling() {
        Schedule s = ScheduleGenerator.generate(monthlyAnnuity(1_000_000, "0.36", 6, Amount.zero(), UNIT_100));

        assertEquals(Amount.of(184600), s.instalmentAmount());
        assertRows(new long[][] {
            {30000, 154600, 0, 184600, 845400},
            {25362, 159238, 0, 184600, 686162},
            {20585, 164015, 0, 184600, 522147},
            {15664, 168936, 0, 184600, 353211},
            {10596, 174004, 0, 184600, 179207},
            {5376, 179207, 0, 184583, 0},
        }, s);
        assertEquals(Amount.of(107583), s.totalInterest());
        assertEquals(Amount.zero(), s.totalFees());
        assertEquals(Amount.of(1107583), s.totalRepayable());
        assertEquals(List.of(UNIT_100), s.parametersUsed(), "rounding unit echoed with rule key and version");
        assertEquals(null, s.lines().getFirst().dueDate());
    }

    @Test
    void TV_SCH_02_equalPrincipalRoundsTheLevelPrincipalAndChargesInterestOnTheReducingBalance() {
        Schedule s = ScheduleGenerator.generate(new ScheduleRequest(Amount.of(1_000_000), AnnualRate.of("0.36"),
                ScheduleMethod.EQUAL_PRINCIPAL, PeriodBasis.MONTHLY, 0, 6, null, List.of(), Amount.zero(), UNIT_100));

        assertEquals(Amount.of(196700), s.instalmentAmount(), "first instalment, interest + principal");
        assertRows(new long[][] {
            {30000, 166700, 0, 196700, 833300},
            {24999, 166700, 0, 191699, 666600},
            {19998, 166700, 0, 186698, 499900},
            {14997, 166700, 0, 181697, 333200},
            {9996, 166700, 0, 176696, 166500},
            {4995, 166500, 0, 171495, 0},
        }, s);
        assertEquals(Amount.of(104985), s.totalInterest());
        assertEquals(Amount.of(1104985), s.totalRepayable());
    }

    @Test
    void TV_SCH_03_actual365InterestUsesActualDaysBetweenDueDates() {
        List<LocalDate> due = List.of(LocalDate.of(2026, 2, 15), LocalDate.of(2026, 3, 15), LocalDate.of(2026, 4, 15),
                LocalDate.of(2026, 5, 15));
        Schedule s = ScheduleGenerator.generate(new ScheduleRequest(Amount.of(500_000), AnnualRate.of("0.24"),
                ScheduleMethod.ANNUITY, PeriodBasis.ACTUAL_365, 30, 4, LocalDate.of(2026, 1, 15), due, Amount.zero(),
                UNIT_100));

        assertEquals(Amount.of(131200), s.instalmentAmount(), "A from r = R × 30 ÷ 365");
        assertRows(new long[][] {
            {10192, 121008, 0, 131200, 378992},
            {6978, 124222, 0, 131200, 254770},
            {5193, 126007, 0, 131200, 128763},
            {2540, 128763, 0, 131303, 0},
        }, s);
        assertEquals(due, s.lines().stream().map(ScheduleLine::dueDate).toList());
        assertEquals(Amount.of(24903), s.totalInterest());
        assertEquals(Amount.of(524903), s.totalRepayable());
    }

    @Test
    void TV_SCH_04_financedFeeIsASeparateComponentNotMixedIntoInterestOrPrincipal() {
        Schedule s = ScheduleGenerator.generate(monthlyAnnuity(1_000_000, "0.36", 6, Amount.of(2500), UNIT_100));

        assertEquals(Amount.of(184600), s.instalmentAmount(), "A excludes the fee");
        assertRows(new long[][] {
            {30000, 154600, 2500, 187100, 845400},
            {25362, 159238, 2500, 187100, 686162},
            {20585, 164015, 2500, 187100, 522147},
            {15664, 168936, 2500, 187100, 353211},
            {10596, 174004, 2500, 187100, 179207},
            {5376, 179207, 2500, 187083, 0},
        }, s);
        assertEquals(Amount.of(107583), s.totalInterest(), "same interest as TV-SCH-01");
        assertEquals(Amount.of(15000), s.totalFees());
        assertEquals(Amount.of(1122583), s.totalRepayable());
    }

    @Test
    void TV_SCH_05_fixedDayPeriodsWithANonDefaultRoundingUnit() {
        RuleValue<Amount> unit1000 = RuleValue.of("product.rounding_unit", "7", Amount.of(1000));
        Schedule s = ScheduleGenerator.generate(new ScheduleRequest(Amount.of(300_000), AnnualRate.of("0.42"),
                ScheduleMethod.ANNUITY, PeriodBasis.FIXED_DAYS, 14, 8, null, List.of(), Amount.zero(), unit1000));

        assertEquals(Amount.of(40000), s.instalmentAmount());
        assertRows(new long[][] {
            {4833, 35167, 0, 40000, 264833},
            {4266, 35734, 0, 40000, 229099},
            {3691, 36309, 0, 40000, 192790},
            {3106, 36894, 0, 40000, 155896},
            {2511, 37489, 0, 40000, 118407},
            {1907, 38093, 0, 40000, 80314},
            {1294, 38706, 0, 40000, 41608},
            {670, 41608, 0, 42278, 0},
        }, s);
        assertEquals(Amount.of(22278), s.totalInterest());
        assertEquals(Amount.of(322278), s.totalRepayable());
        assertEquals(List.of(unit1000), s.parametersUsed());
    }

    @Test
    void LM02_zeroRateAnnuityRepaysPrincipalInEqualParts() {
        Schedule s = ScheduleGenerator.generate(monthlyAnnuity(600_000, "0", 3, Amount.zero(), UNIT_100));
        assertRows(new long[][] {
            {0, 200000, 0, 200000, 400000},
            {0, 200000, 0, 200000, 200000},
            {0, 200000, 0, 200000, 0},
        }, s);
    }

    @Test
    void LM02_principalNeverGoesNegativeWhenInterestOfALongFirstPeriodExceedsTheInstalment() {
        // 600 days to the first due date: interest 59,178 > A = 52,200; the principal part is zero.
        Schedule s = ScheduleGenerator.generate(new ScheduleRequest(Amount.of(100_000), AnnualRate.of("0.36"),
                ScheduleMethod.ANNUITY, PeriodBasis.ACTUAL_365, 30, 2, LocalDate.of(2026, 1, 1),
                List.of(LocalDate.of(2027, 8, 24), LocalDate.of(2027, 9, 23)), Amount.zero(), UNIT_100));
        assertEquals(Amount.of(52200), s.instalmentAmount());
        assertRows(new long[][] {
            {59178, 0, 0, 59178, 100000},
            {2959, 100000, 0, 102959, 0},
        }, s);
    }

    @Test
    void LM02_principalNeverExceedsTheOutstandingBalanceWhenTheRoundedLevelOverpays() {
        // 1,000 ÷ 7 = 142.86 rounds to 200: the balance is repaid after 5 instalments.
        RuleValue<Amount> unit200 = RuleValue.of("product.rounding_unit", "9", Amount.of(200));
        Schedule s = ScheduleGenerator.generate(new ScheduleRequest(Amount.of(1000), AnnualRate.of("0"),
                ScheduleMethod.EQUAL_PRINCIPAL, PeriodBasis.MONTHLY, 0, 7, null, List.of(), Amount.zero(), unit200));
        assertRows(new long[][] {
            {0, 200, 0, 200, 800},
            {0, 200, 0, 200, 600},
            {0, 200, 0, 200, 400},
            {0, 200, 0, 200, 200},
            {0, 200, 0, 200, 0},
            {0, 0, 0, 0, 0},
            {0, 0, 0, 0, 0},
        }, s);
    }

    @Test
    void LM02_equalPrincipalOnActual365NeedsNoPeriodLengthAndCopiesDueDates() {
        List<LocalDate> due = List.of(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 5, 1), LocalDate.of(2026, 6, 1));
        Schedule s = ScheduleGenerator.generate(new ScheduleRequest(Amount.of(300_000), AnnualRate.of("0.30"),
                ScheduleMethod.EQUAL_PRINCIPAL, PeriodBasis.ACTUAL_365, 0, 3, LocalDate.of(2026, 3, 1), due,
                Amount.zero(), UNIT_100));
        assertRows(new long[][] {
            {7644, 100000, 0, 107644, 200000},
            {4932, 100000, 0, 104932, 100000},
            {2548, 100000, 0, 102548, 0},
        }, s);
        assertEquals(due.get(2), s.lines().get(2).dueDate());
    }

    @Test
    void LM02_dueDatesAreCopiedForMonthlyProducts() {
        List<LocalDate> due = List.of(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 2, 5));
        Schedule s = ScheduleGenerator.generate(new ScheduleRequest(Amount.of(200_000), AnnualRate.of("0"),
                ScheduleMethod.ANNUITY, PeriodBasis.MONTHLY, 0, 2, null, due, Amount.zero(), UNIT_100));
        assertEquals(due, s.lines().stream().map(ScheduleLine::dueDate).toList());
    }

    @Test
    void BR_MEM_002_onlyReducingBalanceMethodsAreOffered() {
        assertEquals(List.of(ScheduleMethod.ANNUITY, ScheduleMethod.EQUAL_PRINCIPAL), List.of(ScheduleMethod.values()));
    }

    @Test
    void LM02_unusableTermsAreRejectedWithAStableCode() {
        LocalDate d0 = LocalDate.of(2026, 1, 1);
        LocalDate d1 = LocalDate.of(2026, 2, 1);
        Amount p = Amount.of(100_000);
        AnnualRate r = AnnualRate.of("0.24");
        Amount zero = Amount.zero();
        List<ScheduleRequest> bad = List.of(
                new ScheduleRequest(zero, r, ScheduleMethod.ANNUITY, PeriodBasis.MONTHLY, 0, 1, null, List.of(), zero, UNIT_100),
                new ScheduleRequest(p, r, ScheduleMethod.ANNUITY, PeriodBasis.MONTHLY, 0, 0, null, List.of(), zero, UNIT_100),
                new ScheduleRequest(p, r, ScheduleMethod.ANNUITY, PeriodBasis.MONTHLY, 0, 1, null, List.of(), Amount.of(-1), UNIT_100),
                new ScheduleRequest(p, r, ScheduleMethod.ANNUITY, PeriodBasis.FIXED_DAYS, 0, 1, null, List.of(), zero, UNIT_100),
                new ScheduleRequest(p, r, ScheduleMethod.ANNUITY, PeriodBasis.ACTUAL_365, 0, 1, d0, List.of(d1), zero, UNIT_100),
                new ScheduleRequest(p, r, ScheduleMethod.ANNUITY, PeriodBasis.MONTHLY, 0, 2, null, List.of(d1), zero, UNIT_100),
                new ScheduleRequest(p, r, ScheduleMethod.ANNUITY, PeriodBasis.ACTUAL_365, 30, 1, null, List.of(d1), zero, UNIT_100),
                new ScheduleRequest(p, r, ScheduleMethod.ANNUITY, PeriodBasis.ACTUAL_365, 30, 1, d0, List.of(), zero, UNIT_100),
                new ScheduleRequest(p, r, ScheduleMethod.ANNUITY, PeriodBasis.ACTUAL_365, 30, 1, d0, List.of(d0), zero, UNIT_100),
                new ScheduleRequest(p, r, ScheduleMethod.ANNUITY, PeriodBasis.ACTUAL_365, 30, 2, d0, List.of(d1, d1), zero, UNIT_100));
        for (ScheduleRequest req : bad) {
            LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> ScheduleGenerator.generate(req),
                    req.toString());
            assertEquals(LoanMathInputException.INVALID_TERMS, e.code(), e.getMessage());
        }
    }

    @Test
    void LM02_nonPositiveRoundingUnitIsAnInvalidParameter() {
        RuleValue<Amount> zeroUnit = RuleValue.of("product.rounding_unit", "1", Amount.zero());
        LoanMathInputException e = assertThrows(LoanMathInputException.class,
                () -> ScheduleGenerator.generate(monthlyAnnuity(100_000, "0.24", 2, Amount.zero(), zeroUnit)));
        assertEquals(LoanMathInputException.INVALID_PARAMETER, e.code());
    }
}
