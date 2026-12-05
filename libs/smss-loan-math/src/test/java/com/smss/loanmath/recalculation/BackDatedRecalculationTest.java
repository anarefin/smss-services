package com.smss.loanmath.recalculation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.accrual.AccrualStop;
import com.smss.loanmath.accrual.DatedAccrualStop;
import com.smss.loanmath.allocation.AllocationStep;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import com.smss.loanmath.penalty.PenaltyBasis;
import com.smss.loanmath.penalty.PenaltyCapScope;
import com.smss.loanmath.penalty.PenaltyRate;
import com.smss.loanmath.penalty.PenaltyRatePeriod;
import com.smss.loanmath.schedule.Schedule;
import com.smss.loanmath.schedule.ScheduleLine;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * smss-loan-math#09 (§15.3): back-dated payment recalculation. The loan below is the one of TV-BDR-01:
 * TZS 300,000 at 36 % disbursed 2026-01-01, three monthly instalments of 100,000 principal, instalment 1
 * (interest 9,173) due 2026-02-01. A payment of 109,173 made on 2026-01-30 reaches the loan only after
 * end of day 2026-02-05. Expected values are worked by hand in each test.
 */
class BackDatedRecalculationTest {

    static final LocalDate DISBURSED = LocalDate.of(2026, 1, 1);
    static final LocalDate V = LocalDate.of(2026, 1, 30);
    static final LocalDate LAST = LocalDate.of(2026, 2, 5);
    static final LocalDate TODAY = LocalDate.of(2026, 2, 6);
    static final YearMonth PERIOD = YearMonth.of(2026, 2);
    static final RuleValue<Amount> TAU = RuleValue.of("loan.unpaid_tolerance", "3", Amount.zero());
    static final RuleValue<List<AllocationStep>> ORDER = RuleValue.of("loan.allocation_order", "4", List.of(
            AllocationStep.OVERDUE_INTEREST, AllocationStep.OVERDUE_FEES, AllocationStep.OVERDUE_PENALTIES,
            AllocationStep.OVERDUE_PRINCIPAL, AllocationStep.CURRENT_INTEREST, AllocationStep.CURRENT_FEES,
            AllocationStep.CURRENT_PENALTIES, AllocationStep.CURRENT_PRINCIPAL, AllocationStep.FUTURE_PRINCIPAL));
    static final PenaltyTerms PENALTY = new PenaltyTerms(
            RuleValue.of("product.penalty.grace_days", "1", 1),
            RuleValue.of("product.penalty.basis", "1", PenaltyBasis.OVERDUE_PRINCIPAL_AND_INTEREST),
            RuleValue.of("product.penalty.rate", "1", new PenaltyRate(new BigDecimal("0.001"), PenaltyRatePeriod.PER_DAY)),
            RuleValue.of("product.penalty.cap", "1", Amount.of(50000)),
            RuleValue.of("product.penalty.cap_scope", "1", PenaltyCapScope.LOAN));
    static final RuleValue<Boolean> NO_ACCRUAL_AFTER_MATURITY = RuleValue.of("loan.accrue_after_maturity", "1", false);

    static Schedule schedule() {
        List<ScheduleLine> lines = List.of(
                line(1, LocalDate.of(2026, 2, 1), 9173, 100000, 200000),
                line(2, LocalDate.of(2026, 3, 1), 5523, 100000, 100000),
                line(3, LocalDate.of(2026, 4, 1), 3058, 100000, 0));
        return new Schedule(Amount.of(109173), lines, Amount.of(17754), Amount.zero(), Amount.of(317754), List.of());
    }

    static ScheduleLine line(int n, LocalDate due, long interest, long principal, long balanceAfter) {
        return new ScheduleLine(n, due, Amount.of(interest), Amount.of(principal), Amount.zero(),
                Amount.of(interest + principal), Amount.of(balanceAfter));
    }

    /**
     * What end of day posted 2026-01-30..02-05 without the payment: accrual on 300,000 is 295.890411 a day,
     * posted 296 a day (02-01 true-up included); instalment 1 overdue from 02-02 (DPD 1..4); after one
     * grace day, 109,173 × 0.001 = 109.17 -> 109 penalty a day on 02-03..02-05.
     */
    static List<PostedDay> posted() {
        List<PostedDay> days = new ArrayList<>();
        int[] dpd = {0, 0, 0, 1, 2, 3, 4};
        for (int i = 0; i < dpd.length; i++) {
            days.add(new PostedDay(V.plusDays(i), Amount.of(296), Amount.of(dpd[i] >= 2 ? 109 : 0), dpd[i]));
        }
        return days;
    }

    static RecalculationRequest request(LocalDate valueDate, List<PostedDay> posted) {
        return new RecalculationRequest(new BackDatedPayment("PAY-1", valueDate, Amount.of(109173)), LAST, TODAY, PERIOD,
                AnnualRate.of("0.36"), AccrualStop.NONE, schedule(),
                List.of(new LoanEvent(DISBURSED, LoanEventType.DISBURSEMENT, Amount.of(300000))), posted, TAU, PENALTY, ORDER,
                null, NO_ACCRUAL_AFTER_MATURITY);
    }

    @Test
    void LM09_paymentOnOrAfterTheLastProcessedDateIsNotRecalculated() {
        // Given V on or after the last processed date, then no recalculation and an empty adjustment set
        for (LocalDate v : List.of(LAST, LAST.plusDays(1))) {
            RecalculationResult r = BackDatedRecalculation.recalculate(request(v, List.of()));
            assertFalse(r.recalculated(), v.toString());
            assertEquals(List.of(), r.adjustments(), v.toString());
            assertEquals(List.of(), r.recomputedDpd(), v.toString());
            assertEquals(List.of(), r.parametersUsed(), v.toString());
        }
    }

    @Test
    void LM09_backDatedPaymentReturnsAdjustmentsPerComponentDatedTodayWithValueDateV() {
        // Given the payment value-dated 2026-01-30, before the last processed date 2026-02-05
        RecalculationResult r = BackDatedRecalculation.recalculate(request(V, posted()));

        // Then instalment 1 was current on V: the payment clears its interest 9,173 and principal 100,000.
        // Accrual: 01-30 is unchanged (principal at start of day); 01-31 and 02-01 accrue on 200,000 but the
        // due-date true-up keeps instalment 1 at 9,173, so period 1 nets to zero. 02-02..02-05 accrue
        // 197.260274 a day: posted 197, 198, 197, 197 = 789 instead of 4 × 296 = 1,184 -> −395.
        // Nothing is overdue any more: the 3 × 109 = 327 penalties would not have arisen.
        assertTrue(r.recalculated());
        assertEquals(List.of(
                adj(AdjustmentComponent.INTEREST_ACCRUED, -395),
                adj(AdjustmentComponent.PENALTY, -327),
                adj(AdjustmentComponent.PRINCIPAL_DUE, -100000),
                adj(AdjustmentComponent.INTEREST_DUE, -9173),
                adj(AdjustmentComponent.PENALTY_DUE, -327)), r.adjustments());
        List<DayDpd> dpd = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            dpd.add(new DayDpd(V.plusDays(i), 0));
        }
        assertEquals(dpd, r.recomputedDpd(), "recomputed DPD for every day from V to the last processed date");
        assertEquals(List.of(TAU, ORDER, NO_ACCRUAL_AFTER_MATURITY, PENALTY.graceDays(), PENALTY.basis(), PENALTY.rate(),
                PENALTY.cap(), PENALTY.capScope()), r.parametersUsed());
    }

    static Adjustment adj(AdjustmentComponent c, long delta) {
        return new Adjustment(c, Amount.of(delta), V, TODAY, PERIOD);
    }

    /** Mutable copy of a request, for the variations below. */
    static final class Req {
        BackDatedPayment payment = new BackDatedPayment("PAY-1", V, Amount.of(109173));
        LocalDate last = LAST;
        LocalDate today = TODAY;
        YearMonth period = PERIOD;
        AnnualRate rate = AnnualRate.of("0.36");
        AccrualStop stop = AccrualStop.NONE;
        Schedule schedule = schedule();
        List<LoanEvent> history = new ArrayList<>(List.of(new LoanEvent(DISBURSED, LoanEventType.DISBURSEMENT, Amount.of(300000))));
        List<PostedDay> posted = new ArrayList<>(posted());
        RuleValue<Amount> tau = TAU;
        PenaltyTerms penalty = PENALTY;
        RuleValue<List<AllocationStep>> order = ORDER;
        DatedAccrualStop stopFrom;
        RuleValue<Boolean> accrueAfterMaturity = NO_ACCRUAL_AFTER_MATURITY;

        RecalculationRequest build() {
            return new RecalculationRequest(payment, last, today, period, rate, stop, schedule, history, posted, tau, penalty, order,
                    stopFrom, accrueAfterMaturity);
        }
    }

    @Test
    void LM09_postedAmountsAreInputsOnlyAndOnlyTheDifferenceIsReturned() {
        // Given end of day over-posted the accrual of 02-03 by 5 (301 instead of 296)
        Req q = new Req();
        q.posted.set(4, new PostedDay(V.plusDays(4), Amount.of(301), Amount.of(109), 2));
        List<PostedDay> before = List.copyOf(q.posted);
        RecalculationResult r = BackDatedRecalculation.recalculate(q.build());
        // Then the interest delta is −395 − 5 = −400: a difference against what was posted, not a restated total
        assertEquals(adj(AdjustmentComponent.INTEREST_ACCRUED, -400), r.adjustments().getFirst());
        assertEquals(before, q.posted, "the posted days are never changed");
    }

    @Test
    void LM09_valueDatePostingDateAndAccountingPeriodAreKeptSeparate() {
        // Given February is already closed: today is 2026-02-06 but finance books in 2026-03
        Req q = new Req();
        q.period = YearMonth.of(2026, 3);
        for (Adjustment a : BackDatedRecalculation.recalculate(q.build()).adjustments()) {
            assertEquals(V, a.valueDate(), a.component().name());
            assertEquals(TODAY, a.postingDate(), a.component().name());
            assertEquals(YearMonth.of(2026, 3), a.accountingPeriod(), a.component().name());
        }
    }

    @Test
    void LM09_G7_penaltiesAndAllocationComeFromTheCallersParameters() {
        // Given a fee of 1,000 charged on 01-20 (to instalment 1, next due) and the FR-LSV-020 order:
        // the payment pays current interest 9,173, current fees 1,000, current principal 99,000.
        // Instalment 1 still owes 1,000 principal: DPD 0..4 again; penalty after one grace day on
        // 1,000 principal + 0 interest × 0.001 = 1 a day on 02-03..02-05 -> 3 instead of 327 (−324).
        // Accrual 02-02..02-05 on 201,000 = 198.246575 a day: 198, 198, 199, 198 = 793 vs 1,184 -> −391.
        Req q = new Req();
        q.history.add(new LoanEvent(LocalDate.of(2026, 1, 20), LoanEventType.FEE_CHARGED, Amount.of(1000)));
        RecalculationResult r = BackDatedRecalculation.recalculate(q.build());
        assertEquals(List.of(
                adj(AdjustmentComponent.INTEREST_ACCRUED, -391),
                adj(AdjustmentComponent.PENALTY, -324),
                adj(AdjustmentComponent.PRINCIPAL_DUE, -99000),
                adj(AdjustmentComponent.INTEREST_DUE, -9173),
                adj(AdjustmentComponent.FEE_DUE, -1000),
                adj(AdjustmentComponent.PENALTY_DUE, -324)), r.adjustments());
        assertEquals(List.of(0, 0, 0, 1, 2, 3, 4), r.recomputedDpd().stream().map(DayDpd::daysPastDue).toList());

        // Given the agreement states no penalty (BR-COL-002): none is recomputed, all posted ones reverse
        q.penalty = null;
        r = BackDatedRecalculation.recalculate(q.build());
        assertTrue(r.adjustments().contains(adj(AdjustmentComponent.PENALTY, -327)));
        assertTrue(r.adjustments().contains(adj(AdjustmentComponent.PENALTY_DUE, -327)));
        assertEquals(List.of(TAU, ORDER, NO_ACCRUAL_AFTER_MATURITY), r.parametersUsed());

        // Given an order that never fills fees, the fee stays owed
        q.order = RuleValue.of("loan.allocation_order", "5", List.of(AllocationStep.CURRENT_INTEREST, AllocationStep.CURRENT_PRINCIPAL));
        r = BackDatedRecalculation.recalculate(q.build());
        assertTrue(r.adjustments().contains(adj(AdjustmentComponent.PRINCIPAL_DUE, -100000)));
        assertFalse(r.adjustments().stream().anyMatch(a -> a.component() == AdjustmentComponent.FEE_DUE));
    }

    @Test
    void LM09_afterMaturityNoAccrualAndTheRemainderIsAnOverpayment() {
        // Given a one-instalment loan of 10,000 (interest 100) due 01-10, a fee of 50 charged after maturity
        // (to the last instalment), everything paid on 01-11 (10,150), then a penalty of 20 charged on 01-11
        // with nothing else unpaid (attached to the last instalment). A penalty entry on 01-13, on or after V,
        // is ignored: from V on penalties come from the replay (none here) or from what was posted.
        LocalDate start = LocalDate.of(2026, 1, 1);
        Req q = new Req();
        q.schedule = new Schedule(Amount.of(10100), List.of(new ScheduleLine(1, LocalDate.of(2026, 1, 10), Amount.of(100),
                Amount.of(10000), Amount.zero(), Amount.of(10100), Amount.zero())), Amount.of(100), Amount.zero(), Amount.of(10100), List.of());
        q.history = List.of(
                new LoanEvent(start, LoanEventType.DISBURSEMENT, Amount.of(10000)),
                new LoanEvent(LocalDate.of(2026, 1, 11), LoanEventType.FEE_CHARGED, Amount.of(50)),
                new LoanEvent(LocalDate.of(2026, 1, 11), LoanEventType.PAYMENT, Amount.of(10150)),
                new LoanEvent(LocalDate.of(2026, 1, 11), LoanEventType.PENALTY_CHARGED, Amount.of(20)),
                new LoanEvent(LocalDate.of(2026, 1, 13), LoanEventType.PENALTY_CHARGED, Amount.of(7)));
        LocalDate v = LocalDate.of(2026, 1, 12);
        q.payment = new BackDatedPayment("PAY-2", v, Amount.of(500));
        q.last = LocalDate.of(2026, 1, 15);
        q.today = LocalDate.of(2026, 1, 16);
        q.penalty = null;
        q.posted = new ArrayList<>();
        for (LocalDate d = v; !d.isAfter(q.last); d = d.plusDays(1)) {
            q.posted.add(new PostedDay(d, Amount.zero(), Amount.zero(), 0));
        }
        // When 500 is paid back-dated to 01-12: the overdue penalty 20 is paid, 480 is left unapplied
        RecalculationResult r = BackDatedRecalculation.recalculate(q.build());
        assertEquals(List.of(
                new Adjustment(AdjustmentComponent.PENALTY_DUE, Amount.of(-20), v, q.today, PERIOD),
                new Adjustment(AdjustmentComponent.OVERPAYMENT, Amount.of(480), v, q.today, PERIOD)), r.adjustments());
        assertEquals(4, r.recomputedDpd().size());
    }

    static Stream<Arguments> invalidTerms() {
        LocalDate d0 = DISBURSED;
        return Stream.of(
                Arguments.of("no payment", (Consumer<Req>) q -> q.payment = null),
                Arguments.of("no value date", (Consumer<Req>) q -> q.payment = new BackDatedPayment("P", null, Amount.of(1))),
                Arguments.of("no last processed date", (Consumer<Req>) q -> q.last = null),
                Arguments.of("no amount", (Consumer<Req>) q -> q.payment = new BackDatedPayment("P", V, null)),
                Arguments.of("zero amount", (Consumer<Req>) q -> q.payment = new BackDatedPayment("P", V, Amount.zero())),
                Arguments.of("no posting date", (Consumer<Req>) q -> q.today = null),
                Arguments.of("posting before last processed", (Consumer<Req>) q -> q.today = LAST.minusDays(1)),
                Arguments.of("no accounting period", (Consumer<Req>) q -> q.period = null),
                Arguments.of("no rate", (Consumer<Req>) q -> q.rate = null),
                Arguments.of("no accrual stop", (Consumer<Req>) q -> q.stop = null),
                Arguments.of("no schedule", (Consumer<Req>) q -> q.schedule = null),
                Arguments.of("empty schedule", (Consumer<Req>) q -> q.schedule = new Schedule(Amount.zero(), List.of(),
                        Amount.zero(), Amount.zero(), Amount.zero(), List.of())),
                Arguments.of("event without date", (Consumer<Req>) q -> q.history.add(new LoanEvent(null, LoanEventType.PAYMENT, Amount.of(1)))),
                Arguments.of("event without type", (Consumer<Req>) q -> q.history.add(new LoanEvent(V, null, Amount.of(1)))),
                Arguments.of("event without amount", (Consumer<Req>) q -> q.history.add(new LoanEvent(V, LoanEventType.PAYMENT, null))),
                Arguments.of("event with zero amount", (Consumer<Req>) q -> q.history.add(new LoanEvent(V, LoanEventType.PAYMENT, Amount.zero()))),
                Arguments.of("two disbursements", (Consumer<Req>) q -> q.history.add(new LoanEvent(d0, LoanEventType.DISBURSEMENT, Amount.of(1)))),
                Arguments.of("no disbursement", (Consumer<Req>) q -> q.history = List.of()),
                Arguments.of("value date before disbursement", (Consumer<Req>) q -> q.payment =
                        new BackDatedPayment("P", d0.minusDays(1), Amount.of(1))),
                Arguments.of("event before disbursement", (Consumer<Req>) q -> q.history.add(
                        new LoanEvent(d0.minusDays(1), LoanEventType.FEE_CHARGED, Amount.of(1)))),
                Arguments.of("event after last processed", (Consumer<Req>) q -> q.history.add(
                        new LoanEvent(LAST.plusDays(1), LoanEventType.PAYMENT, Amount.of(1)))),
                Arguments.of("due date missing", (Consumer<Req>) q -> q.schedule = new Schedule(Amount.zero(),
                        List.of(line(1, null, 0, 300000, 0)), Amount.zero(), Amount.zero(), Amount.zero(), List.of())),
                Arguments.of("due date not after disbursement", (Consumer<Req>) q -> q.schedule = new Schedule(Amount.zero(),
                        List.of(line(1, d0, 0, 300000, 0)), Amount.zero(), Amount.zero(), Amount.zero(), List.of())),
                Arguments.of("schedule principal differs", (Consumer<Req>) q -> q.schedule = new Schedule(Amount.zero(),
                        List.of(line(1, LAST, 0, 200000, 0)), Amount.zero(), Amount.zero(), Amount.zero(), List.of())),
                Arguments.of("posted day without date", (Consumer<Req>) q -> q.posted.set(0, new PostedDay(null, Amount.zero(), Amount.zero(), 0))),
                Arguments.of("posted day without accrual", (Consumer<Req>) q -> q.posted.set(0, new PostedDay(V, null, Amount.zero(), 0))),
                Arguments.of("posted day without penalty", (Consumer<Req>) q -> q.posted.set(0, new PostedDay(V, Amount.zero(), null, 0))),
                Arguments.of("posted day before V", (Consumer<Req>) q -> q.posted.set(0, new PostedDay(V.minusDays(1), Amount.zero(), Amount.zero(), 0))),
                Arguments.of("posted day after last", (Consumer<Req>) q -> q.posted.set(0, new PostedDay(LAST.plusDays(1), Amount.zero(), Amount.zero(), 0))),
                Arguments.of("posted day twice", (Consumer<Req>) q -> q.posted.set(0, q.posted.get(1))),
                Arguments.of("posted day missing", (Consumer<Req>) q -> q.posted.removeFirst()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidTerms")
    void LM09_invalidTermsAreRejected(String what, Consumer<Req> change) {
        Req q = new Req();
        change.accept(q);
        RecalculationRequest req = q.build();
        assertEquals(LoanMathInputException.INVALID_TERMS,
                assertThrows(LoanMathInputException.class, () -> BackDatedRecalculation.recalculate(req)).code(), what);
    }

    static Stream<Arguments> invalidParameters() {
        return Stream.of(
                Arguments.of("no τ", (Consumer<Req>) q -> q.tau = null),
                Arguments.of("no allocation order", (Consumer<Req>) q -> q.order = null),
                Arguments.of("no grace days", (Consumer<Req>) q -> q.penalty = new PenaltyTerms(null, PENALTY.basis(), PENALTY.rate(),
                        PENALTY.cap(), PENALTY.capScope())),
                Arguments.of("no cap scope", (Consumer<Req>) q -> q.penalty = new PenaltyTerms(PENALTY.graceDays(), PENALTY.basis(),
                        PENALTY.rate(), PENALTY.cap(), null)),
                Arguments.of("no cap scope (0.10.0 constructor)", (Consumer<Req>) q -> q.penalty = legacyTerms()),
                Arguments.of("no accrue-after-maturity", (Consumer<Req>) q -> q.accrueAfterMaturity = null));
    }

    @SuppressWarnings("deprecation")
    static PenaltyTerms legacyTerms() {
        return new PenaltyTerms(PENALTY.graceDays(), PENALTY.basis(), PENALTY.rate(), PENALTY.cap());
    }

    @Test
    @SuppressWarnings("deprecation")
    void LM09_the0_10_0ConstructorHasNoAccrueAfterMaturityAndIsRejected() {
        Req q = new Req();
        RecalculationRequest req = new RecalculationRequest(q.payment, q.last, q.today, q.period, q.rate, q.stop, q.schedule,
                q.history, q.posted, q.tau, q.penalty, q.order);
        assertEquals(null, req.accrualStoppedFrom());
        assertEquals(LoanMathInputException.INVALID_PARAMETER,
                assertThrows(LoanMathInputException.class, () -> BackDatedRecalculation.recalculate(req)).code());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidParameters")
    void LM09_invalidParametersAreRejectedByTheComposedFunctions(String what, Consumer<Req> change) {
        Req q = new Req();
        change.accept(q);
        RecalculationRequest req = q.build();
        assertEquals(LoanMathInputException.INVALID_PARAMETER,
                assertThrows(LoanMathInputException.class, () -> BackDatedRecalculation.recalculate(req)).code(), what);
    }

    // Review fixes 0.11.0 --------------------------------------------------------------------------

    /** Loan of 10,000 at 36 %, one instalment (interest 100) due 01-10, nothing paid; 50 back-dated to 01-12. */
    static Req maturedLoan() {
        Req q = new Req();
        q.schedule = new Schedule(Amount.of(10100), List.of(new ScheduleLine(1, LocalDate.of(2026, 1, 10), Amount.of(100),
                Amount.of(10000), Amount.zero(), Amount.of(10100), Amount.zero())), Amount.of(100), Amount.zero(), Amount.of(10100), List.of());
        q.history = List.of(new LoanEvent(LocalDate.of(2026, 1, 1), LoanEventType.DISBURSEMENT, Amount.of(10000)));
        q.payment = new BackDatedPayment("PAY-3", LocalDate.of(2026, 1, 12), Amount.of(50));
        q.last = LocalDate.of(2026, 1, 15);
        q.today = LocalDate.of(2026, 1, 16);
        q.penalty = null;
        q.posted = new ArrayList<>();
        for (LocalDate d = q.payment.valueDate(); !d.isAfter(q.last); d = d.plusDays(1)) {
            q.posted.add(new PostedDay(d, Amount.zero(), Amount.zero(), 0));
        }
        return q;
    }

    static Adjustment at(Req q, AdjustmentComponent c, long delta) {
        return new Adjustment(c, Amount.of(delta), q.payment.valueDate(), q.today, PERIOD);
    }

    @Test
    void LM09_15_3_accrualAfterMaturityIsTheCallersParameter() {
        // Without accrual after maturity: the 50 pays overdue interest, nothing accrues after 01-10.
        Req q = maturedLoan();
        RecalculationResult r = BackDatedRecalculation.recalculate(q.build());
        assertEquals(List.of(at(q, AdjustmentComponent.INTEREST_DUE, -50)), r.adjustments());
        assertEquals(List.of(TAU, ORDER, NO_ACCRUAL_AFTER_MATURITY), r.parametersUsed());

        // With it: 10,000 × 0.36 ÷ 365 = 9.863014 a day from 01-11, posted 10, 10, 10, 9, 10 (cumulative
        // 9.86 -> 10, 19.73 -> 20, 29.59 -> 30, 39.45 -> 39, 49.32 -> 49) and owed as interest at once.
        // V..last accrue 10 + 10 + 9 + 10 = 39 against 0 posted; interest owed falls by the 50 paid either way.
        RuleValue<Boolean> accrue = RuleValue.of("loan.accrue_after_maturity", "2", true);
        q.accrueAfterMaturity = accrue;
        r = BackDatedRecalculation.recalculate(q.build());
        assertEquals(List.of(at(q, AdjustmentComponent.INTEREST_ACCRUED, 39), at(q, AdjustmentComponent.INTEREST_DUE, -50)),
                r.adjustments());
        assertEquals(List.of(TAU, ORDER, accrue), r.parametersUsed());
        assertEquals(List.of(2, 3, 4, 5), r.recomputedDpd().stream().map(DayDpd::daysPastDue).toList());
    }

    @Test
    void LM09_15_2_aDatedAccrualStopStopsTheReplayedAccrualFromItsDate() {
        // Written off from 01-14 with accrual after maturity: only 01-12 and 01-13 accrue (10 + 10).
        Req q = maturedLoan();
        q.accrueAfterMaturity = RuleValue.of("loan.accrue_after_maturity", "2", true);
        q.stopFrom = new DatedAccrualStop(AccrualStop.WRITTEN_OFF, LocalDate.of(2026, 1, 14));
        RecalculationResult r = BackDatedRecalculation.recalculate(q.build());
        assertEquals(at(q, AdjustmentComponent.INTEREST_ACCRUED, 20), r.adjustments().getFirst());

        // TV-BDR-01's loan classified Loss from 02-04: the recomputed 02-04 and 02-05 accrual (197 + 197) goes,
        // so −395 becomes −789; everything else as without the stop.
        Req loss = new Req();
        loss.stopFrom = new DatedAccrualStop(AccrualStop.LOSS, LocalDate.of(2026, 2, 4));
        assertEquals(List.of(
                adj(AdjustmentComponent.INTEREST_ACCRUED, -789),
                adj(AdjustmentComponent.PENALTY, -327),
                adj(AdjustmentComponent.PRINCIPAL_DUE, -100000),
                adj(AdjustmentComponent.INTEREST_DUE, -9173),
                adj(AdjustmentComponent.PENALTY_DUE, -327)), BackDatedRecalculation.recalculate(loss.build()).adjustments());

        // The whole-replay stop still applies before the dated one takes over: nothing accrues V..last,
        // against 7 × 296 posted.
        Req both = new Req();
        both.stop = AccrualStop.LOSS;
        both.stopFrom = new DatedAccrualStop(AccrualStop.WRITTEN_OFF, LocalDate.of(2026, 2, 4));
        assertEquals(adj(AdjustmentComponent.INTEREST_ACCRUED, -2072),
                BackDatedRecalculation.recalculate(both.build()).adjustments().getFirst());
    }

    @Test
    void LM09_G7_penaltyCapScopeIsTheCallers() {
        // Two instalments of 10,000 principal and 100 interest due 01-10 and 01-20. A penalty of 150 charged
        // on 01-05 attaches to instalment 1, which a payment on 01-10 clears except that penalty (the order
        // never pays penalties). Instalment 2 is overdue from 01-21; 1 is paid back-dated to 01-22 (overdue
        // interest). From 01-22 (DPD 2, grace 1) the penalty is 10,000 × 0.01 = 100 a day for 4 days, cap 300.
        Req q = new Req();
        q.schedule = new Schedule(Amount.zero(), List.of(
                new ScheduleLine(1, LocalDate.of(2026, 1, 10), Amount.of(100), Amount.of(10000), Amount.zero(), Amount.of(10100), Amount.of(10000)),
                new ScheduleLine(2, LocalDate.of(2026, 1, 20), Amount.of(100), Amount.of(10000), Amount.zero(), Amount.of(10100), Amount.zero())),
                Amount.of(200), Amount.zero(), Amount.of(20200), List.of());
        q.history = List.of(
                new LoanEvent(LocalDate.of(2026, 1, 1), LoanEventType.DISBURSEMENT, Amount.of(20000)),
                new LoanEvent(LocalDate.of(2026, 1, 5), LoanEventType.PENALTY_CHARGED, Amount.of(150)),
                new LoanEvent(LocalDate.of(2026, 1, 10), LoanEventType.PAYMENT, Amount.of(10100)));
        q.order = RuleValue.of("loan.allocation_order", "6", List.of(AllocationStep.OVERDUE_INTEREST, AllocationStep.OVERDUE_PRINCIPAL,
                AllocationStep.CURRENT_INTEREST, AllocationStep.CURRENT_PRINCIPAL));
        q.payment = new BackDatedPayment("PAY-4", LocalDate.of(2026, 1, 22), Amount.of(1));
        q.last = LocalDate.of(2026, 1, 25);
        q.today = LocalDate.of(2026, 1, 26);
        q.posted = new ArrayList<>();
        for (LocalDate d = q.payment.valueDate(); !d.isAfter(q.last); d = d.plusDays(1)) {
            q.posted.add(new PostedDay(d, Amount.zero(), Amount.zero(), 0));
        }
        RuleValue<PenaltyCapScope> loan = RuleValue.of("product.penalty.cap_scope", "1", PenaltyCapScope.LOAN);
        RuleValue<PenaltyCapScope> instalment = RuleValue.of("product.penalty.cap_scope", "2", PenaltyCapScope.INSTALMENT);
        q.penalty = new PenaltyTerms(PENALTY.graceDays(), RuleValue.of("product.penalty.basis", "2", PenaltyBasis.OVERDUE_PRINCIPAL),
                RuleValue.of("product.penalty.rate", "2", new PenaltyRate(new BigDecimal("0.01"), PenaltyRatePeriod.PER_DAY)),
                RuleValue.of("product.penalty.cap", "2", Amount.of(300)), loan);

        // Loan scope: 150 already charged leaves room for 150 (100 + 50).
        RecalculationResult r = BackDatedRecalculation.recalculate(q.build());
        assertTrue(r.adjustments().contains(at(q, AdjustmentComponent.PENALTY, 150)), r.adjustments().toString());
        assertTrue(r.parametersUsed().contains(loan));

        // Instalment scope: instalment 2 has nothing charged yet, room for 300 (3 × 100).
        q.penalty = new PenaltyTerms(q.penalty.graceDays(), q.penalty.basis(), q.penalty.rate(), q.penalty.cap(), instalment);
        r = BackDatedRecalculation.recalculate(q.build());
        assertTrue(r.adjustments().contains(at(q, AdjustmentComponent.PENALTY, 300)), r.adjustments().toString());
        assertTrue(r.parametersUsed().contains(instalment));
    }
}
