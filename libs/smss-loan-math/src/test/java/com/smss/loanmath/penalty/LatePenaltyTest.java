package com.smss.loanmath.penalty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * smss-loan-math#08 (FR-LSV-011 calculation, G7): late penalty for one loan-day. Grace days, basis,
 * rate and cap are caller parameters (rule engine); the penalty is a separate component from fees.
 * Expected values are worked by hand below each test.
 */
class LatePenaltyTest {

    private static final LocalDate DAY = LocalDate.of(2027, 3, 20);
    private static final RuleValue<Integer> GRACE_3 = RuleValue.of("product.penalty.grace_days", "2", 3);
    private static final RuleValue<PenaltyBasis> ON_PRINCIPAL =
            RuleValue.of("product.penalty.basis", "2", PenaltyBasis.OVERDUE_PRINCIPAL);
    private static final RuleValue<PenaltyRate> DAILY_0_1_PCT =
            RuleValue.of("product.penalty.rate", "2", new PenaltyRate(new BigDecimal("0.001"), PenaltyRatePeriod.PER_DAY));
    private static final RuleValue<Amount> CAP_10000 = RuleValue.of("product.penalty.cap", "2", Amount.of(10000));
    private static final OverdueAmounts OVERDUE = new OverdueAmounts(Amount.of(154600), Amount.of(30000), Amount.of(2000));

    private static PenaltyRequest request(int daysLate, Amount chargedToDate) {
        return new PenaltyRequest(DAY, OVERDUE, daysLate, chargedToDate, GRACE_3, ON_PRINCIPAL, DAILY_0_1_PCT, CAP_10000);
    }

    @Test
    void LM08_FR_LSV_011_penaltyIsZeroWithinGraceDays() {
        // Given grace 3 days, when the instalment is 0..3 days late, then no penalty is charged
        for (int days = 0; days <= 3; days++) {
            PenaltyResult r = LatePenalty.charge(request(days, Amount.zero()));
            assertEquals(Amount.zero(), r.penalty(), "day " + days);
            assertTrue(r.withinGrace(), "day " + days);
            assertFalse(r.capped());
            assertEquals(Amount.zero(), r.chargedAfter());
        }
    }

    @Test
    void LM08_FR_LSV_011_penaltyAfterGraceIsBasisTimesDailyRateRoundedToShillings() {
        // 154,600 × 0.001 = 154.60 -> 155 (half-up), on day 4 (first day after grace)
        PenaltyResult r = LatePenalty.charge(request(4, Amount.of(1000)));
        assertEquals(Amount.of(155), r.penalty());
        assertEquals(Amount.of(155), r.uncappedPenalty());
        assertEquals(Amount.of(154600), r.basisAmount());
        assertEquals(Amount.of(1155), r.chargedAfter());
        assertFalse(r.withinGrace());
        assertFalse(r.capped());
        assertEquals(DAY, r.date());
        assertEquals(List.of(GRACE_3, ON_PRINCIPAL, DAILY_0_1_PCT, CAP_10000), r.parametersUsed());
    }

    @Test
    void LM08_FR_LSV_011_penaltyNeverExceedsTheCapPassedIn() {
        // charged so far 9,900 of cap 10,000: only 100 of the 155 is charged
        PenaltyResult r = LatePenalty.charge(request(10, Amount.of(9900)));
        assertEquals(Amount.of(100), r.penalty());
        assertEquals(Amount.of(155), r.uncappedPenalty());
        assertEquals(Amount.of(10000), r.chargedAfter());
        assertTrue(r.capped());
        // cap reached (or exceeded by an earlier cap): nothing more
        assertEquals(Amount.zero(), LatePenalty.charge(request(11, Amount.of(10000))).penalty());
        PenaltyResult over = LatePenalty.charge(request(11, Amount.of(12000)));
        assertEquals(Amount.zero(), over.penalty());
        assertEquals(Amount.of(12000), over.chargedAfter());
        assertTrue(over.capped());
    }

    @Test
    void LM08_FR_LSV_011_exactlyAtTheCapIsNotCapped() {
        PenaltyResult r = LatePenalty.charge(request(10, Amount.of(9845)));
        assertEquals(Amount.of(155), r.penalty());
        assertFalse(r.capped());
    }

    @Test
    void LM08_FR_LSV_011_penaltyIsASeparateComponentFromFeesWhateverTheBasis() {
        // Fees and earlier penalties are never part of OVERDUE_PRINCIPAL / _AND_INTEREST
        assertEquals(Amount.of(185), charge(PenaltyBasis.OVERDUE_PRINCIPAL_AND_INTEREST, DAILY_0_1_PCT).penalty()); // 184.6
        assertEquals(Amount.of(187), charge(PenaltyBasis.OVERDUE_PRINCIPAL_INTEREST_AND_FEES, DAILY_0_1_PCT).penalty()); // 186.6
        assertEquals(Amount.of(186600), charge(PenaltyBasis.OVERDUE_PRINCIPAL_INTEREST_AND_FEES, DAILY_0_1_PCT).basisAmount());
    }

    @Test
    void LM08_FR_LSV_011_annualRateIsDividedBy365AndRoundedOnce() {
        // 154,600 × 0.365 ÷ 365 = 154.60 -> 155; 154,500 × 0.36 ÷ 365 = 152.38 -> 152
        RuleValue<PenaltyRate> annual = RuleValue.of("product.penalty.rate", "3",
                new PenaltyRate(new BigDecimal("0.365"), PenaltyRatePeriod.PER_ANNUM_ACTUAL_365));
        assertEquals(Amount.of(155), charge(PenaltyBasis.OVERDUE_PRINCIPAL, annual).penalty());
        RuleValue<PenaltyRate> r36 = RuleValue.of("product.penalty.rate", "3",
                new PenaltyRate(new BigDecimal("0.36"), PenaltyRatePeriod.PER_ANNUM_ACTUAL_365));
        PenaltyRequest req = new PenaltyRequest(DAY, new OverdueAmounts(Amount.of(154500), Amount.zero(), Amount.zero()), 5,
                Amount.zero(), GRACE_3, ON_PRINCIPAL, r36, CAP_10000);
        assertEquals(Amount.of(152), LatePenalty.charge(req).penalty());
    }

    private static PenaltyResult charge(PenaltyBasis basis, RuleValue<PenaltyRate> rate) {
        return LatePenalty.charge(new PenaltyRequest(DAY, OVERDUE, 5, Amount.zero(), GRACE_3,
                RuleValue.of("product.penalty.basis", "2", basis), rate, CAP_10000));
    }

    static Stream<Arguments> invalid() {
        PenaltyRequest ok = request(5, Amount.zero());
        RuleValue<PenaltyRate> neg = RuleValue.of("r", "1", new PenaltyRate(new BigDecimal("-0.001"), PenaltyRatePeriod.PER_DAY));
        RuleValue<PenaltyRate> fine = RuleValue.of("r", "1", new PenaltyRate(new BigDecimal("0.0000001"), PenaltyRatePeriod.PER_DAY));
        RuleValue<PenaltyRate> huge = RuleValue.of("r", "1", new PenaltyRate(new BigDecimal("1E999999999"), PenaltyRatePeriod.PER_DAY));
        RuleValue<PenaltyRate> noValue = RuleValue.of("r", "1", new PenaltyRate(null, PenaltyRatePeriod.PER_DAY));
        RuleValue<PenaltyRate> noPeriod = RuleValue.of("r", "1", new PenaltyRate(BigDecimal.ONE, null));
        String p = LoanMathInputException.INVALID_PARAMETER;
        String t = LoanMathInputException.INVALID_TERMS;
        return Stream.of(
                c(p,r -> with(r, null, r.basis(), r.rate(), r.cap())),
                c(p,r -> with(r, RuleValue.of("g", "1", -1), r.basis(), r.rate(), r.cap())),
                c(p,r -> with(r, r.graceDays(), null, r.rate(), r.cap())),
                c(p,r -> with(r, r.graceDays(), r.basis(), null, r.cap())),
                c(p,r -> with(r, r.graceDays(), r.basis(), neg, r.cap())),
                c(p,r -> with(r, r.graceDays(), r.basis(), fine, r.cap())),
                c(p,r -> with(r, r.graceDays(), r.basis(), huge, r.cap())),
                c(p,r -> with(r, r.graceDays(), r.basis(), noValue, r.cap())),
                c(p,r -> with(r, r.graceDays(), r.basis(), noPeriod, r.cap())),
                c(p,r -> with(r, r.graceDays(), r.basis(), r.rate(), null)),
                c(p,r -> with(r, r.graceDays(), r.basis(), r.rate(),
                        RuleValue.of("c", "1", Amount.of(-1)))),
                c(t,r -> new PenaltyRequest(null, r.overdue(), 5,
                        Amount.zero(), r.graceDays(), r.basis(), r.rate(), r.cap())),
                c(t,r -> new PenaltyRequest(DAY, r.overdue(), -1,
                        Amount.zero(), r.graceDays(), r.basis(), r.rate(), r.cap())),
                c(t,r -> new PenaltyRequest(DAY, null, 5,
                        Amount.zero(), r.graceDays(), r.basis(), r.rate(), r.cap())),
                c(t,r -> new PenaltyRequest(DAY,
                        new OverdueAmounts(null, Amount.zero(), Amount.zero()), 5, Amount.zero(), r.graceDays(), r.basis(), r.rate(), r.cap())),
                c(t,r -> new PenaltyRequest(DAY,
                        new OverdueAmounts(Amount.zero(), null, Amount.zero()), 5, Amount.zero(), r.graceDays(), r.basis(), r.rate(), r.cap())),
                c(t,r -> new PenaltyRequest(DAY,
                        new OverdueAmounts(Amount.zero(), Amount.zero(), null), 5, Amount.zero(), r.graceDays(), r.basis(), r.rate(), r.cap())),
                c(t,r -> new PenaltyRequest(DAY,
                        new OverdueAmounts(Amount.of(-1), Amount.zero(), Amount.zero()), 5, Amount.zero(), r.graceDays(), r.basis(), r.rate(), r.cap())),
                c(t,r -> new PenaltyRequest(DAY,
                        new OverdueAmounts(Amount.zero(), Amount.of(-1), Amount.zero()), 5, Amount.zero(), r.graceDays(), r.basis(), r.rate(), r.cap())),
                c(t,r -> new PenaltyRequest(DAY,
                        new OverdueAmounts(Amount.zero(), Amount.zero(), Amount.of(-1)), 5, Amount.zero(), r.graceDays(), r.basis(), r.rate(), r.cap())),
                c(t,r -> new PenaltyRequest(DAY, r.overdue(), 5,
                        null, r.graceDays(), r.basis(), r.rate(), r.cap())),
                c(t,r -> new PenaltyRequest(DAY, r.overdue(), 5,
                        Amount.of(-1), r.graceDays(), r.basis(), r.rate(), r.cap())))
                .map(c -> Arguments.of(c.code(), c.change().apply(ok)));
    }

    private record Case(String code, UnaryOperator<PenaltyRequest> change) {
    }

    private static Case c(String code, UnaryOperator<PenaltyRequest> change) {
        return new Case(code, change);
    }

    private static PenaltyRequest with(PenaltyRequest r, RuleValue<Integer> grace, RuleValue<PenaltyBasis> basis,
            RuleValue<PenaltyRate> rate, RuleValue<Amount> cap) {
        return new PenaltyRequest(r.date(), r.overdue(), r.daysLate(), r.chargedToDate(), grace, basis, rate, cap);
    }

    @ParameterizedTest
    @MethodSource("invalid")
    void LM08_everyRegulatoryOrProductValueIsAValidatedParameter(String code, PenaltyRequest request) {
        assertEquals(code, assertThrows(LoanMathInputException.class, () -> LatePenalty.charge(request)).code());
    }
}
