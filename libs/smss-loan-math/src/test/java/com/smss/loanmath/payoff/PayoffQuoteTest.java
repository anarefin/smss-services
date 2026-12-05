package com.smss.loanmath.payoff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.accrual.AccrualRequest;
import com.smss.loanmath.accrual.AccrualStop;
import com.smss.loanmath.accrual.DailyAccrual;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** smss-loan-math#06, SRS §15.7 payoff quote (BR-LSV-003, LC-02, FR-LSV-025). */
class PayoffQuoteTest {

    private static final AnnualRate R36 = AnnualRate.of("0.360000");
    // TV-SCH-01 after instalment 2 is paid: balance 686,162; instalment 3 (interest 20,585) due 2026-04-30.
    private static final LocalDate DUE_2 = LocalDate.of(2026, 3, 31);
    private static final LocalDate DUE_3 = LocalDate.of(2026, 4, 30);
    private static final Amount BALANCE_AFTER_2 = Amount.of(686162);
    private static final Amount INTEREST_3 = Amount.of(20585);

    private static PayoffRequest afterInstalment2(LocalDate d) {
        return new PayoffRequest(d, BALANCE_AFTER_2, R36, DUE_2, DUE_3, INTEREST_3, Amount.zero(), Amount.zero(),
                Amount.zero());
    }

    @Test
    void LM06_15_7_tvSch01AfterInstalment2MidPeriodInterestIsTheAccrualFromTheLastDueDateToD() {
        LocalDate d = LocalDate.of(2026, 4, 15);
        Payoff p = PayoffQuote.quote(afterInstalment2(d));

        // 686,162 × 0.36 ÷ 365 = 676.762521 per day (6 decimals); 15 days = 10,151.437815 → 10,151.
        assertEquals(new BigDecimal("676.762521").multiply(BigDecimal.valueOf(15)), new BigDecimal("10151.437815"));
        assertEquals(d, p.payoffDate());
        assertEquals(Amount.of(686162), p.principal());
        assertEquals(Amount.of(10151), p.interestAccrued());
        assertEquals(Amount.zero(), p.interestOverdue());
        assertEquals(Amount.zero(), p.fees());
        assertEquals(Amount.zero(), p.penalties());
        assertEquals(Amount.of(696313), p.total());
        assertEquals(List.of(), p.parametersUsed());
    }

    @Test
    void LM06_15_7_interestToDMatchesTheSection15_2DailyAccrualRunDayByDay() {
        LocalDate d = LocalDate.of(2026, 4, 22);
        BigDecimal accrued = BigDecimal.ZERO;
        Amount posted = Amount.zero();
        for (LocalDate day = DUE_2.plusDays(1); !day.isAfter(d); day = day.plusDays(1)) {
            var r = DailyAccrual.accrue(new AccrualRequest(day, BALANCE_AFTER_2, R36, accrued, posted, null,
                    AccrualStop.NONE));
            accrued = r.accruedAfter();
            posted = r.postedAfter();
        }
        assertEquals(posted, PayoffQuote.quote(afterInstalment2(d)).interestAccrued());
    }

    @Test
    void LM06_15_7_dOnTheDueDateGivesTheScheduledInterestOfThatInstalment() {
        // 30 days × 676.762521 = 20,302.87563 → 20,303 accrued; the §15.2 true-up makes it 20,585.
        Payoff p = PayoffQuote.quote(afterInstalment2(DUE_3));

        assertEquals(INTEREST_3, p.interestAccrued());
        assertEquals(Amount.of(706747), p.total());
    }

    @Test
    void LM06_15_7_dOnTheLastDueDateAccruesNothing() {
        Payoff p = PayoffQuote.quote(afterInstalment2(DUE_2));

        assertEquals(Amount.zero(), p.interestAccrued());
        assertEquals(BALANCE_AFTER_2, p.total());
    }

    @Test
    void LM06_15_7_noInterestAfterD() {
        // The quote on D does not grow with the rest of the term: it equals the accrual to D and no more.
        Payoff d1 = PayoffQuote.quote(afterInstalment2(DUE_2.plusDays(1)));
        assertEquals(Amount.of(677), d1.interestAccrued());
        assertEquals(Amount.of(686839), d1.total());
    }

    @Test
    void LM06_BR_LSV_003_LC_02_thereIsNoEarlySettlementFeeComponent() {
        List<String> components = Arrays.stream(Payoff.class.getRecordComponents()).map(RecordComponent::getName).toList();
        assertEquals(List.of("payoffDate", "principal", "interestOverdue", "interestAccrued", "fees", "penalties", "total",
                "parametersUsed"), components);
        List<String> inputs = Arrays.stream(PayoffRequest.class.getRecordComponents()).map(RecordComponent::getName).toList();
        assertEquals(List.of("payoffDate", "principalOutstanding", "annualRate", "interestAccruedFrom", "nextDueDate",
                "nextScheduledInterest", "interestOverdue", "feesDue", "penaltiesDue"), inputs);
    }

    @Test
    void LM06_15_7_componentsAreItemisedAndTheTotalIsRoundedHalfUpToTheShilling() {
        // Instalment 3 unpaid (interest 20,585 overdue), D 10 days into instalment 4's period.
        PayoffRequest req = new PayoffRequest(LocalDate.of(2026, 5, 10), BALANCE_AFTER_2, R36, DUE_3,
                LocalDate.of(2026, 5, 31), Amount.of(15664), INTEREST_3, Amount.of(5000), Amount.of("1234.50"));
        Payoff p = PayoffQuote.quote(req);

        assertEquals(BALANCE_AFTER_2, p.principal());
        assertEquals(INTEREST_3, p.interestOverdue());
        assertEquals(Amount.of(6768), p.interestAccrued()); // 10 × 676.762521 = 6,767.62521 → 6,768
        assertEquals(Amount.of(5000), p.fees());
        assertEquals(Amount.of("1234.50"), p.penalties());
        assertEquals(Amount.of(719750), p.total()); // 719,749.50 → 719,750
    }

    @Test
    void LM06_15_7_resultListIsADefensiveCopy() {
        Payoff p = new Payoff(DUE_2, Amount.zero(), Amount.zero(), Amount.zero(), Amount.zero(), Amount.zero(),
                Amount.zero(), new java.util.ArrayList<>());
        assertThrows(UnsupportedOperationException.class, () -> p.parametersUsed().add(null));
    }

    // Input validation ------------------------------------------------------------------------------

    private static PayoffRequest with(UnaryOperator<Object[]> change) {
        Object[] a = {LocalDate.of(2026, 4, 15), BALANCE_AFTER_2, R36, DUE_2, DUE_3, INTEREST_3, Amount.zero(),
                Amount.zero(), Amount.zero()};
        a = change.apply(a);
        return new PayoffRequest((LocalDate) a[0], (Amount) a[1], (AnnualRate) a[2], (LocalDate) a[3], (LocalDate) a[4],
                (Amount) a[5], (Amount) a[6], (Amount) a[7], (Amount) a[8]);
    }

    private static UnaryOperator<Object[]> set(int index, Object value) {
        return a -> {
            a[index] = value;
            return a;
        };
    }

    static Stream<PayoffRequest> invalidTerms() {
        Amount negative = Amount.of(-1);
        return Stream.of(
                with(set(0, null)), with(set(1, null)), with(set(2, null)), with(set(3, null)), with(set(4, null)),
                with(set(5, null)), with(set(6, null)), with(set(7, null)), with(set(8, null)),
                with(set(1, negative)), with(set(5, negative)), with(set(6, negative)), with(set(7, negative)),
                with(set(8, negative)),
                // D before the date interest accrues from, after the next due date, or an empty period.
                with(set(0, DUE_2.minusDays(1))), with(set(0, DUE_3.plusDays(1))),
                with(a -> {
                    a[0] = DUE_2;
                    a[4] = DUE_2;
                    return a;
                }));
    }

    @ParameterizedTest
    @MethodSource("invalidTerms")
    void LM06_15_7_invalidTermsAreRejected(PayoffRequest request) {
        assertEquals(LoanMathInputException.INVALID_TERMS,
                assertThrows(LoanMathInputException.class, () -> PayoffQuote.quote(request)).code());
    }
}
