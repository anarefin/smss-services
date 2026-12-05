package com.smss.loanmath.allocation;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Repayment allocation waterfall (BR-LSV-002, FR-LSV-020/-022/-023 calculation, decision G7): entry
 * point. Used by loan-servicing, back-dated recalculation (§15.3) and migration-service history replay.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. The order is a
 * {@code RuleValue} the caller takes from the rule engine and is echoed in {@code parametersUsed()}.
 * <ul>
 *   <li>Steps are filled strictly in the given order; within a step, instalments oldest first (earliest
 *       due date, ties by lowest number). A step not in the order is never filled.</li>
 *   <li>Each fill takes the smaller of what is left of the payment and what the component still owes.
 *       A partial payment is applied as far as it goes (FR-LSV-022).</li>
 *   <li>Whatever is left after the last step is returned as {@code overpayment}, never applied
 *       (FR-LSV-023).</li>
 *   <li>Buckets on the value date V: due before V is OVERDUE, due from V through
 *       {@code currentDueThrough} is CURRENT, later is FUTURE (principal only).</li>
 *   <li>FR-LSV-024 (reduce instalments or shorten tenor) is the caller's: FUTURE_PRINCIPAL fills
 *       report the prepaid principal per instalment, oldest first.</li>
 * </ul>
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public final class RepaymentAllocation {

    private RepaymentAllocation() {
    }

    /** Mutable working state of one instalment. */
    private static final class Working {
        final InstalmentBalance in;
        final DueBucket bucket;
        final Map<AllocationComponent, Amount> remaining = new EnumMap<>(AllocationComponent.class);
        final Map<AllocationComponent, Amount> paid = new EnumMap<>(AllocationComponent.class);

        Working(InstalmentBalance in, DueBucket bucket) {
            this.in = in;
            this.bucket = bucket;
            for (AllocationComponent c : AllocationComponent.values()) {
                remaining.put(c, in.outstanding().of(c));
                paid.put(c, Amount.zero());
            }
        }

        ComponentAmounts amounts(Map<AllocationComponent, Amount> m) {
            return new ComponentAmounts(m.get(AllocationComponent.INTEREST), m.get(AllocationComponent.FEES),
                    m.get(AllocationComponent.PENALTIES), m.get(AllocationComponent.PRINCIPAL));
        }
    }

    /**
     * Allocates one payment.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_PARAMETER} for a missing or
     *         empty order, or one with a null or repeated step; {@link LoanMathInputException#INVALID_TERMS}
     *         for a missing value date, a {@code currentDueThrough} missing or before the value date, a
     *         missing or non-positive payment, a repeated instalment number, or an instalment with a
     *         missing due date or a missing or negative amount
     */
    public static AllocationResult allocate(AllocationRequest request) {
        List<AllocationStep> order = order(request.order());
        LocalDate v = request.valueDate();
        LocalDate through = request.currentDueThrough();
        if (v == null || through == null || through.isBefore(v)) {
            throw terms("value date and current-due-through date (on or after it) are required, was " + v + " / " + through);
        }
        Amount payment = request.payment();
        if (payment == null || payment.value().signum() <= 0) {
            throw terms("payment must be positive, was " + payment);
        }
        List<Working> loan = new ArrayList<>();
        Set<Integer> numbers = new HashSet<>();
        for (InstalmentBalance i : request.instalments()) {
            validate(i);
            if (!numbers.add(i.number())) {
                throw terms("instalment number " + i.number() + " appears twice");
            }
            DueBucket bucket = i.dueDate().isBefore(v) ? DueBucket.OVERDUE
                    : i.dueDate().isAfter(through) ? DueBucket.FUTURE : DueBucket.CURRENT;
            loan.add(new Working(i, bucket));
        }
        loan.sort(Comparator.comparing((Working w) -> w.in.dueDate()).thenComparingInt(w -> w.in.number()));

        Amount left = payment;
        List<AllocationLine> lines = new ArrayList<>();
        for (AllocationStep step : order) {
            for (Working w : loan) {
                Amount owed = w.remaining.get(step.component());
                if (w.bucket != step.bucket() || owed.value().signum() == 0 || left.value().signum() == 0) {
                    continue;
                }
                Amount applied = owed.compareTo(left) <= 0 ? owed : left;
                w.remaining.put(step.component(), owed.minus(applied));
                w.paid.put(step.component(), w.paid.get(step.component()).plus(applied));
                left = left.minus(applied);
                lines.add(new AllocationLine(step, w.in.number(), applied));
            }
        }
        List<InstalmentAllocation> instalments = new ArrayList<>();
        for (Working w : loan) {
            ComponentAmounts paid = w.amounts(w.paid);
            ComponentAmounts remaining = w.amounts(w.remaining);
            instalments.add(new InstalmentAllocation(w.in.number(), w.in.dueDate(), w.bucket, paid, remaining,
                    status(w.bucket, remaining.total(), w.in.paidBefore().plus(paid.total()))));
        }
        return new AllocationResult(payment, lines, instalments, payment.minus(left), left, List.of(request.order()));
    }

    private static InstalmentStatus status(DueBucket bucket, Amount remaining, Amount everPaid) {
        if (remaining.value().signum() == 0) {
            return InstalmentStatus.PAID;
        }
        if (bucket == DueBucket.OVERDUE) {
            return InstalmentStatus.OVERDUE;
        }
        return everPaid.value().signum() > 0 ? InstalmentStatus.PARTIALLY_PAID : InstalmentStatus.DUE;
    }

    private static List<AllocationStep> order(RuleValue<List<AllocationStep>> rule) {
        if (rule == null || rule.value().isEmpty()) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "allocation order is required and must not be empty (rule engine value, BR-LSV-002 / FR-LSV-020)");
        }
        Set<AllocationStep> seen = EnumSet.noneOf(AllocationStep.class);
        for (AllocationStep s : rule.value()) {
            if (s == null || !seen.add(s)) {
                throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                        "allocation order must list each step at most once and no null step, was " + rule.value()
                                + " (rule " + rule.ruleKey() + " v" + rule.ruleVersion() + ")");
            }
        }
        return rule.value();
    }

    private static void validate(InstalmentBalance i) {
        ComponentAmounts o = i.outstanding();
        if (i.dueDate() == null || o == null || negative(i.paidBefore())) {
            throw terms("instalment " + i.number() + " needs a due date, outstanding amounts and a paid-before amount >= 0");
        }
        for (AllocationComponent c : AllocationComponent.values()) {
            if (negative(o.of(c))) {
                throw terms("outstanding " + c + " of instalment " + i.number() + " must be present and not negative, was " + o.of(c));
            }
        }
    }

    private static boolean negative(Amount a) {
        return a == null || a.value().signum() < 0;
    }

    private static LoanMathInputException terms(String message) {
        return new LoanMathInputException(LoanMathInputException.INVALID_TERMS, message);
    }
}
