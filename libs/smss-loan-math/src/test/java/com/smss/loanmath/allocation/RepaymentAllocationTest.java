package com.smss.loanmath.allocation;

import static com.smss.loanmath.allocation.AllocationStep.CURRENT_FEES;
import static com.smss.loanmath.allocation.AllocationStep.CURRENT_INTEREST;
import static com.smss.loanmath.allocation.AllocationStep.CURRENT_PENALTIES;
import static com.smss.loanmath.allocation.AllocationStep.CURRENT_PRINCIPAL;
import static com.smss.loanmath.allocation.AllocationStep.FUTURE_PRINCIPAL;
import static com.smss.loanmath.allocation.AllocationStep.OVERDUE_FEES;
import static com.smss.loanmath.allocation.AllocationStep.OVERDUE_INTEREST;
import static com.smss.loanmath.allocation.AllocationStep.OVERDUE_PENALTIES;
import static com.smss.loanmath.allocation.AllocationStep.OVERDUE_PRINCIPAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * smss-loan-math#08 (BR-LSV-002 / FR-LSV-020, -022, -023 calculation, G7): allocation of a payment
 * across components and instalments in the caller's order. Instalments are TV-SCH-01 lines 1–4;
 * expected values are worked by hand in the comments.
 */
class RepaymentAllocationTest {

    private static final LocalDate VALUE = LocalDate.of(2027, 3, 20);
    private static final LocalDate CURRENT_THROUGH = LocalDate.of(2027, 4, 10);
    /** FR-LSV-020 order as loan-servicing would pass it (fees before penalties is the caller's choice). */
    private static final RuleValue<List<AllocationStep>> FR_LSV_020 = RuleValue.of("loan.allocation_order", "4",
            List.of(OVERDUE_INTEREST, OVERDUE_FEES, OVERDUE_PENALTIES, OVERDUE_PRINCIPAL,
                    CURRENT_INTEREST, CURRENT_FEES, CURRENT_PENALTIES, CURRENT_PRINCIPAL, FUTURE_PRINCIPAL));

    private static InstalmentBalance inst(int n, String due, long interest, long fees, long penalties, long principal, long paidBefore) {
        return new InstalmentBalance(n, LocalDate.parse(due),
                new ComponentAmounts(Amount.of(interest), Amount.of(fees), Amount.of(penalties), Amount.of(principal)),
                Amount.of(paidBefore));
    }

    /** 1 and 2 overdue (with a penalty on 1, a fee on 2), 3 current, 4 future. */
    private static List<InstalmentBalance> loan() {
        return List.of(
                inst(1, "2027-02-10", 30000, 0, 500, 154600, 0),
                inst(2, "2027-03-10", 25362, 1000, 0, 159238, 0),
                inst(3, "2027-04-10", 20585, 0, 0, 164015, 0),
                inst(4, "2027-05-10", 15664, 0, 0, 168936, 0));
    }

    private static AllocationResult allocate(long payment, List<InstalmentBalance> instalments, RuleValue<List<AllocationStep>> order) {
        return RepaymentAllocation.allocate(new AllocationRequest(VALUE, CURRENT_THROUGH, Amount.of(payment), instalments, order));
    }

    private static AllocationLine line(AllocationStep step, int n, long amount) {
        return new AllocationLine(step, n, Amount.of(amount));
    }

    @Test
    void LM08_FR_LSV_020_componentsAreFilledStrictlyInTheGivenOrderOldestInstalmentFirst() {
        // 100,000: overdue interest 30,000 + 25,362; overdue fee 1,000; overdue penalty 500;
        // overdue principal of instalment 1 gets the remaining 43,138
        AllocationResult r = allocate(100000, loan(), FR_LSV_020);
        assertEquals(List.of(line(OVERDUE_INTEREST, 1, 30000), line(OVERDUE_INTEREST, 2, 25362), line(OVERDUE_FEES, 2, 1000),
                line(OVERDUE_PENALTIES, 1, 500), line(OVERDUE_PRINCIPAL, 1, 43138)), r.lines());
        assertEquals(Amount.of(100000), r.allocated());
        assertEquals(Amount.zero(), r.overpayment());
        assertEquals(List.of(FR_LSV_020), r.parametersUsed());
    }

    @Test
    void LM08_FR_LSV_022_partialPaymentShowsPaidPerComponentPerInstalmentAndStatuses() {
        AllocationResult r = allocate(100000, loan(), FR_LSV_020);
        InstalmentAllocation i1 = r.instalments().get(0);
        assertEquals(new ComponentAmounts(Amount.of(30000), Amount.zero(), Amount.of(500), Amount.of(43138)), i1.paid());
        assertEquals(new ComponentAmounts(Amount.zero(), Amount.zero(), Amount.zero(), Amount.of(111462)), i1.remaining());
        assertEquals(DueBucket.OVERDUE, i1.bucket());
        assertEquals(List.of(InstalmentStatus.OVERDUE, InstalmentStatus.OVERDUE, InstalmentStatus.DUE, InstalmentStatus.DUE),
                r.instalments().stream().map(InstalmentAllocation::status).toList());
        assertEquals(List.of(DueBucket.OVERDUE, DueBucket.OVERDUE, DueBucket.CURRENT, DueBucket.FUTURE),
                r.instalments().stream().map(InstalmentAllocation::bucket).toList());

        // Paid on the due date of instalment 3 with 1 and 2 already paid: 100,000 = interest 20,585 + principal 79,415
        List<InstalmentBalance> current = List.of(inst(1, "2027-02-10", 0, 0, 0, 0, 184600), inst(2, "2027-03-10", 0, 0, 0, 0, 184600),
                inst(3, "2027-03-20", 20585, 0, 0, 164015, 0), inst(4, "2027-04-20", 15664, 0, 0, 168936, 50));
        AllocationResult p = RepaymentAllocation.allocate(new AllocationRequest(VALUE, VALUE, Amount.of(100000), current, FR_LSV_020));
        assertEquals(List.of(line(CURRENT_INTEREST, 3, 20585), line(CURRENT_PRINCIPAL, 3, 79415)), p.lines());
        assertEquals(List.of(InstalmentStatus.PAID, InstalmentStatus.PAID, InstalmentStatus.PARTIALLY_PAID, InstalmentStatus.PARTIALLY_PAID),
                p.instalments().stream().map(InstalmentAllocation::status).toList());
        assertEquals(Amount.of(84600), p.instalments().get(2).remaining().principal());
    }

    @Test
    void LM08_FR_LSV_023_excessOverTotalOutstandingIsReturnedAsOverpaymentNeverApplied() {
        // outstanding: 185,100 + 185,600 + 184,600 + future principal 168,936 = 724,236 (future interest 15,664 is not due)
        AllocationResult r = allocate(750000, loan(), FR_LSV_020);
        assertEquals(Amount.of(724236), r.allocated());
        assertEquals(Amount.of(25764), r.overpayment());
        assertEquals(line(FUTURE_PRINCIPAL, 4, 168936), r.lines().getLast());
        assertEquals(Amount.of(15664), r.instalments().get(3).remaining().interest());
        assertEquals(List.of(InstalmentStatus.PAID, InstalmentStatus.PAID, InstalmentStatus.PAID, InstalmentStatus.PARTIALLY_PAID),
                r.instalments().stream().map(InstalmentAllocation::status).toList());
    }

    @Test
    void LM08_theOrderIsAParameterAndStepsNotInItAreNeverFilled() {
        RuleValue<List<AllocationStep>> principalFirst = RuleValue.of("loan.allocation_order", "9",
                List.of(OVERDUE_PRINCIPAL, OVERDUE_INTEREST));
        // 200,000: principal of 1 (154,600) then of 2 (45,400); no interest reached
        assertEquals(List.of(line(OVERDUE_PRINCIPAL, 1, 154600), line(OVERDUE_PRINCIPAL, 2, 45400)),
                allocate(200000, loan(), principalFirst).lines());
        // only overdue interest in the order: 55,362 applied, 4,638 returned
        AllocationResult r = allocate(60000, loan(), RuleValue.of("loan.allocation_order", "9", List.of(OVERDUE_INTEREST)));
        assertEquals(Amount.of(55362), r.allocated());
        assertEquals(Amount.of(4638), r.overpayment());
    }

    @Test
    void LM08_oldestInstalmentFirstWhateverTheInputOrderTiesByNumber() {
        List<InstalmentBalance> shuffled = List.of(inst(3, "2027-03-01", 300, 0, 0, 0, 0), inst(2, "2027-02-01", 200, 0, 0, 0, 0),
                inst(1, "2027-02-01", 100, 0, 0, 0, 0));
        AllocationResult r = allocate(450, shuffled, FR_LSV_020);
        assertEquals(List.of(line(OVERDUE_INTEREST, 1, 100), line(OVERDUE_INTEREST, 2, 200), line(OVERDUE_INTEREST, 3, 150)), r.lines());
        assertEquals(List.of(1, 2, 3), r.instalments().stream().map(InstalmentAllocation::number).toList());
    }

    @Test
    void LM08_componentAccessorByComponent() {
        ComponentAmounts c = new ComponentAmounts(Amount.of(1), Amount.of(2), Amount.of(3), Amount.of(4));
        assertEquals(List.of(Amount.of(1), Amount.of(2), Amount.of(3), Amount.of(4)),
                Arrays.stream(AllocationComponent.values()).map(c::of).toList());
        assertEquals(Amount.of(10), c.total());
        assertEquals(DueBucket.FUTURE, FUTURE_PRINCIPAL.bucket());
        assertEquals(AllocationComponent.PENALTIES, CURRENT_PENALTIES.component());
    }

    static Stream<Arguments> invalid() {
        String p = LoanMathInputException.INVALID_PARAMETER;
        String t = LoanMathInputException.INVALID_TERMS;
        List<InstalmentBalance> dup = new ArrayList<>(loan());
        dup.add(inst(1, "2027-06-10", 1, 0, 0, 0, 0));
        ComponentAmounts zero = new ComponentAmounts(Amount.zero(), Amount.zero(), Amount.zero(), Amount.zero());
        return Stream.of(
                c(p, r -> order(r, null)),
                c(p, r -> order(r, RuleValue.of("o", "1", List.of()))),
                c(p, r -> order(r, RuleValue.of("o", "1", Arrays.asList(OVERDUE_INTEREST, null)))),
                c(p, r -> order(r, RuleValue.of("o", "1", List.of(OVERDUE_INTEREST, OVERDUE_INTEREST)))),
                c(t, r -> new AllocationRequest(null, CURRENT_THROUGH, r.payment(), r.instalments(), r.order())),
                c(t, r -> new AllocationRequest(VALUE, null, r.payment(), r.instalments(), r.order())),
                c(t, r -> new AllocationRequest(VALUE, VALUE.minusDays(1), r.payment(), r.instalments(), r.order())),
                c(t, r -> new AllocationRequest(VALUE, CURRENT_THROUGH, null, r.instalments(), r.order())),
                c(t, r -> new AllocationRequest(VALUE, CURRENT_THROUGH, Amount.zero(), r.instalments(), r.order())),
                c(t, r -> instalments(r, dup)),
                c(t, r -> instalments(r, List.of(new InstalmentBalance(1, null, zero, Amount.zero())))),
                c(t, r -> instalments(r, List.of(new InstalmentBalance(1, VALUE, null, Amount.zero())))),
                c(t, r -> instalments(r, List.of(new InstalmentBalance(1, VALUE, zero, null)))),
                c(t, r -> instalments(r, List.of(new InstalmentBalance(1, VALUE, zero, Amount.of(-1))))),
                c(t, r -> instalments(r, List.of(inst(1, "2027-02-10", -1, 0, 0, 0, 0)))),
                c(t, r -> instalments(r, List.of(new InstalmentBalance(1, VALUE,
                        new ComponentAmounts(Amount.zero(), null, Amount.zero(), Amount.zero()), Amount.zero())))))
                .map(c -> Arguments.of(c.code(), c.change().apply(
                        new AllocationRequest(VALUE, CURRENT_THROUGH, Amount.of(100), loan(), FR_LSV_020))));
    }

    private record Case(String code, UnaryOperator<AllocationRequest> change) {
    }

    private static Case c(String code, UnaryOperator<AllocationRequest> change) {
        return new Case(code, change);
    }

    private static AllocationRequest order(AllocationRequest r, RuleValue<List<AllocationStep>> order) {
        return new AllocationRequest(r.valueDate(), r.currentDueThrough(), r.payment(), r.instalments(), order);
    }

    private static AllocationRequest instalments(AllocationRequest r, List<InstalmentBalance> instalments) {
        return new AllocationRequest(r.valueDate(), r.currentDueThrough(), r.payment(), instalments, r.order());
    }

    @ParameterizedTest
    @MethodSource("invalid")
    void LM08_invalidOrderOrTermsAreRejectedWithAStableCode(String code, AllocationRequest request) {
        assertEquals(code, assertThrows(LoanMathInputException.class, () -> RepaymentAllocation.allocate(request)).code());
    }
}
