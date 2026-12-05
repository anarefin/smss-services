package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.accrual.AccrualRequest;
import com.smss.loanmath.accrual.AccrualResult;
import com.smss.loanmath.accrual.AccrualStop;
import com.smss.loanmath.accrual.DailyAccrual;
import com.smss.loanmath.allocation.AllocationRequest;
import com.smss.loanmath.allocation.AllocationResult;
import com.smss.loanmath.allocation.ComponentAmounts;
import com.smss.loanmath.allocation.InstalmentAllocation;
import com.smss.loanmath.allocation.InstalmentBalance;
import com.smss.loanmath.allocation.RepaymentAllocation;
import com.smss.loanmath.dpd.DaysPastDue;
import com.smss.loanmath.dpd.DpdRequest;
import com.smss.loanmath.dpd.InstalmentDue;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import com.smss.loanmath.penalty.LatePenalty;
import com.smss.loanmath.penalty.OverdueAmounts;
import com.smss.loanmath.penalty.PenaltyCapScope;
import com.smss.loanmath.penalty.PenaltyRequest;
import com.smss.loanmath.schedule.ScheduleLine;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * §15.3 back-dated payment recalculation: entry point. Used by loan-servicing when a payment's value
 * date V is before the loan's last processed date (FR-LSV-021).
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. τ, the allocation order, whether
 * interest accrues after maturity and the penalty parameters (cap scope included) are {@code RuleValue}s in
 * the request and are echoed in {@code parametersUsed()}, in that order.
 * It composes the library's own functions: {@link DailyAccrual}, {@link RepaymentAllocation},
 * {@link DaysPastDue} and {@link LatePenalty}.
 *
 * <p>V on or after the last processed date: nothing is recalculated and the result is empty. Otherwise
 * the loan is replayed twice from the disbursement date to the last processed date, day by day:
 * <ol>
 *   <li>Accrual (§15.2) on the principal outstanding at the start of the day, for the instalment next due
 *       on or after the day, with the due-date true-up. After maturity only when the caller's
 *       {@code accrueAfterMaturity} is true: accumulated afresh from the last due date, posted to whole
 *       shillings and owed at once as interest of the last instalment. Stopped (FR-LSV-010) on every day by
 *       {@code accrualStop} and from its date on by {@code accrualStoppedFrom}.</li>
 *   <li>The day's history events in the order given: PAYMENT is allocated by {@link RepaymentAllocation}
 *       (CURRENT = due from the value date through the next due date on or after it); FEE_CHARGED adds to
 *       the fees of the instalment next due on or after the day (the last one after maturity);
 *       PENALTY_CHARGED before V is attached as below. On V the new payment is allocated after them.</li>
 *   <li>From V on: DPD at end of day ({@link DaysPastDue}, unpaid = principal + interest + fees) and the
 *       day's penalty: {@link LatePenalty} on the overdue amounts (instalments due before the day), days
 *       late = DPD, penalty charged to date within the caller's cap scope (the whole loan, or the instalment
 *       the penalty attaches to). A penalty attaches to the oldest instalment with unpaid principal,
 *       interest or fees (the last instalment when none).</li>
 * </ol>
 * The <b>recalculated</b> replay includes the new payment and recomputes penalties from V on (none
 * without penalty terms); the <b>as-posted</b> replay leaves the payment out and takes the penalties
 * from V on from {@code posted}. The result carries only the differences, each dated today with value
 * date V and the caller's accounting period:
 * <ul>
 *   <li>INTEREST_ACCRUED, PENALTY: recomputed − posted, summed over V..last processed date.</li>
 *   <li>PRINCIPAL_DUE, INTEREST_DUE, FEE_DUE, PENALTY_DUE: what is still owed at the end of the last
 *       processed date, recalculated − as-posted (negative: the payment and any reallocation reduced it).</li>
 *   <li>OVERPAYMENT: money left unapplied, recalculated − as-posted (FR-LSV-023).</li>
 * </ul>
 * Components without a difference are left out. Posted amounts are inputs only: nothing is restated;
 * loan-servicing reverses and replaces with these deltas. The recomputed DPD is returned for every day
 * from V to the last processed date.
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#09")
public final class BackDatedRecalculation {

    private BackDatedRecalculation() {
    }

    /**
     * Rolls back to V, applies the payment, replays to the last processed date and returns the differences.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_TERMS} for missing or
     *         inconsistent terms, history or posted days (see the checks below);
     *         {@link LoanMathInputException#INVALID_PARAMETER} for a missing accrue-after-maturity value or
     *         penalty cap scope, and from the composed functions for a missing or invalid τ, allocation order or
     *         penalty parameter
     */
    public static RecalculationResult recalculate(RecalculationRequest request) {
        BackDatedPayment payment = request.payment();
        LocalDate last = request.lastProcessedDate();
        if (payment == null || payment.valueDate() == null || last == null) {
            throw terms("a payment with a value date and the last processed date are required");
        }
        LocalDate v = payment.valueDate();
        if (!v.isBefore(last)) {
            return new RecalculationResult(false, List.of(), List.of(), List.of());
        }
        LocalDate start = validate(request);
        Map<LocalDate, PostedDay> posted = posted(request.posted(), v, last);

        Replay asPosted = new Replay(request, start, false, posted);
        Replay recalculated = new Replay(request, start, true, null);

        Map<AdjustmentComponent, Amount> delta = new EnumMap<>(AdjustmentComponent.class);
        Amount postedAccrual = Amount.zero();
        Amount postedPenalty = Amount.zero();
        for (PostedDay p : request.posted()) {
            postedAccrual = postedAccrual.plus(p.accruedInterest());
            postedPenalty = postedPenalty.plus(p.penalty());
        }
        delta.put(AdjustmentComponent.INTEREST_ACCRUED, recalculated.accrued.minus(postedAccrual));
        delta.put(AdjustmentComponent.PENALTY, recalculated.penalties.minus(postedPenalty));
        ComponentAmounts now = recalculated.owed();
        ComponentAmounts before = asPosted.owed();
        delta.put(AdjustmentComponent.PRINCIPAL_DUE, now.principal().minus(before.principal()));
        delta.put(AdjustmentComponent.INTEREST_DUE, now.interest().minus(before.interest()));
        delta.put(AdjustmentComponent.FEE_DUE, now.fees().minus(before.fees()));
        delta.put(AdjustmentComponent.PENALTY_DUE, now.penalties().minus(before.penalties()));
        delta.put(AdjustmentComponent.OVERPAYMENT, recalculated.overpayment.minus(asPosted.overpayment));

        List<Adjustment> adjustments = new ArrayList<>();
        delta.forEach((component, amount) -> {
            if (amount.value().signum() != 0) {
                adjustments.add(new Adjustment(component, amount, v, request.postingDate(), request.accountingPeriod()));
            }
        });
        List<RuleValue<?>> used = new ArrayList<>(List.of(request.unpaidTolerance(), request.allocationOrder(),
                request.accrueAfterMaturity()));
        PenaltyTerms p = request.penalty();
        if (p != null) {
            used.addAll(List.of(p.graceDays(), p.basis(), p.rate(), p.cap(), p.capScope()));
        }
        return new RecalculationResult(true, adjustments, recalculated.dpd, used);
    }

    /** Checks the terms and history; returns the disbursement date (the replay's first day). */
    private static LocalDate validate(RecalculationRequest request) {
        LocalDate v = request.payment().valueDate();
        LocalDate last = request.lastProcessedDate();
        if (request.accrueAfterMaturity() == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "accrue-after-maturity is required (rule engine value): the library holds no post-maturity policy");
        }
        if (request.penalty() != null && request.penalty().capScope() == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "penalty cap scope is required (product / rule engine value)");
        }
        Amount amount = request.payment().amount();
        if (amount == null || amount.value().signum() <= 0) {
            throw terms("payment amount must be positive, was " + amount);
        }
        if (request.postingDate() == null || request.postingDate().isBefore(last) || request.accountingPeriod() == null) {
            throw terms("posting date (on or after the last processed date " + last + ") and accounting period are required, was "
                    + request.postingDate() + " / " + request.accountingPeriod());
        }
        if (request.annualRate() == null || request.accrualStop() == null || request.schedule() == null
                || request.schedule().lines().isEmpty()) {
            throw terms("annual rate, accrual stop and a schedule with at least one instalment are required");
        }
        LocalDate start = null;
        Amount disbursed = null;
        for (LoanEvent e : request.history()) {
            if (e.valueDate() == null || e.type() == null || e.amount() == null || e.amount().value().signum() <= 0) {
                throw terms("every history event needs a value date, a type and a positive amount, was " + e);
            }
            if (e.type() == LoanEventType.DISBURSEMENT) {
                if (start != null) {
                    throw terms("the history must hold exactly one DISBURSEMENT");
                }
                start = e.valueDate();
                disbursed = e.amount();
            }
        }
        if (start == null) {
            throw terms("the history must hold exactly one DISBURSEMENT");
        }
        if (v.isBefore(start)) {
            throw terms("value date " + v + " is before the disbursement date " + start);
        }
        for (LoanEvent e : request.history()) {
            if (e.valueDate().isBefore(start) || e.valueDate().isAfter(last)) {
                throw terms("history event " + e + " is outside " + start + ".." + last);
            }
        }
        Amount principal = Amount.zero();
        LocalDate previous = start;
        for (ScheduleLine l : request.schedule().lines()) {
            if (l.dueDate() == null || !l.dueDate().isAfter(previous)) {
                throw terms("due dates must be strictly increasing after the disbursement date, instalment " + l.number()
                        + " is due " + l.dueDate());
            }
            previous = l.dueDate();
            principal = principal.plus(l.principal());
        }
        if (principal.compareTo(disbursed) != 0) {
            throw terms("disbursed " + disbursed + " differs from the schedule's principal " + principal);
        }
        return start;
    }

    /** One posted day for each day from V to the last processed date. */
    private static Map<LocalDate, PostedDay> posted(List<PostedDay> days, LocalDate v, LocalDate last) {
        Map<LocalDate, PostedDay> byDate = new HashMap<>();
        for (PostedDay p : days) {
            if (p.date() == null || p.accruedInterest() == null || p.penalty() == null
                    || p.date().isBefore(v) || p.date().isAfter(last) || byDate.put(p.date(), p) != null) {
                throw terms("posted days need a date in " + v + ".." + last + " (each once), an accrual and a penalty, was " + p);
            }
        }
        long window = ChronoUnit.DAYS.between(v, last) + 1;
        if (byDate.size() != window) {
            throw terms("posted results are required for every day " + v + ".." + last + " (" + window + " days), got " + byDate.size());
        }
        return byDate;
    }

    /** One day-by-day replay of the loan from the disbursement to the last processed date. */
    private static final class Replay {

        /** Working state of one instalment. */
        private static final class Instalment {
            final ScheduleLine line;
            ComponentAmounts owed;
            Amount paid = Amount.zero();
            Amount charged = Amount.zero();

            Instalment(ScheduleLine line) {
                this.line = line;
                this.owed = new ComponentAmounts(line.interest(), line.fee(), Amount.zero(), line.principal());
            }

            Amount unpaid() {
                return owed.interest().plus(owed.fees()).plus(owed.principal());
            }

            void add(Amount interest, Amount fees, Amount penalties) {
                owed = new ComponentAmounts(owed.interest().plus(interest), owed.fees().plus(fees), owed.penalties().plus(penalties),
                        owed.principal());
            }
        }

        private final RecalculationRequest request;
        private final List<Instalment> loan = new ArrayList<>();
        private BigDecimal periodAccrued = BigDecimal.ZERO;
        private Amount periodPosted = Amount.zero();
        private Amount charged = Amount.zero();
        Amount overpayment = Amount.zero();
        Amount accrued = Amount.zero();
        Amount penalties = Amount.zero();
        final List<DayDpd> dpd = new ArrayList<>();

        Replay(RecalculationRequest request, LocalDate start, boolean withPayment, Map<LocalDate, PostedDay> posted) {
            this.request = request;
            request.schedule().lines().forEach(l -> loan.add(new Instalment(l)));
            LocalDate v = request.payment().valueDate();
            for (LocalDate d = start; !d.isAfter(request.lastProcessedDate()); d = d.plusDays(1)) {
                Amount dayAccrual = accrue(d, start);
                for (LoanEvent e : request.history()) {
                    if (e.valueDate().equals(d)) {
                        apply(e, d, v);
                    }
                }
                if (withPayment && d.equals(v)) {
                    allocate(request.payment().amount(), d);
                }
                if (!d.isBefore(v)) {
                    int days = daysPastDue(d);
                    Amount penalty = posted != null ? posted.get(d).penalty() : penalty(d, days);
                    charge(penalty);
                    accrued = accrued.plus(dayAccrual);
                    penalties = penalties.plus(penalty);
                    dpd.add(new DayDpd(d, days));
                }
            }
        }

        private Amount accrue(LocalDate d, LocalDate start) {
            Instalment current = nextDueOnOrAfter(d);
            boolean matured = current == null;
            if (!d.isAfter(start) || matured && !request.accrueAfterMaturity().value()) {
                return Amount.zero();
            }
            boolean dueDay = !matured && d.equals(current.line.dueDate());
            AccrualStop stop = request.accrualStoppedFrom() == null || request.accrualStoppedFrom().on(d) == AccrualStop.NONE
                    ? request.accrualStop() : request.accrualStoppedFrom().reason();
            AccrualResult r = DailyAccrual.accrue(new AccrualRequest(d, owed().principal(), request.annualRate(), periodAccrued,
                    periodPosted, dueDay ? current.line.interest() : null, stop));
            periodAccrued = dueDay ? BigDecimal.ZERO : r.accruedAfter();
            periodPosted = dueDay ? Amount.zero() : r.postedAfter();
            Amount day = r.postedAmount().plus(r.trueUp());
            if (matured) {
                // After maturity the accrued interest is due at once, on the last instalment.
                loan.getLast().add(day, Amount.zero(), Amount.zero());
            }
            return day;
        }

        private void apply(LoanEvent e, LocalDate d, LocalDate v) {
            switch (e.type()) {
                case PAYMENT -> allocate(e.amount(), d);
                case FEE_CHARGED -> {
                    Instalment next = nextDueOnOrAfter(d);
                    (next != null ? next : loan.getLast()).add(Amount.zero(), e.amount(), Amount.zero());
                }
                case PENALTY_CHARGED -> {
                    if (d.isBefore(v)) {
                        charge(e.amount());
                    }
                }
                case DISBURSEMENT -> {
                    // The replay starts from it: the schedule's principal is the disbursed amount.
                }
            }
        }

        private void allocate(Amount amount, LocalDate d) {
            Instalment next = nextDueOnOrAfter(d);
            List<InstalmentBalance> balances = new ArrayList<>();
            loan.forEach(i -> balances.add(new InstalmentBalance(i.line.number(), i.line.dueDate(), i.owed, i.paid)));
            AllocationResult r = RepaymentAllocation.allocate(new AllocationRequest(d, next != null ? next.line.dueDate() : d,
                    amount, balances, request.allocationOrder()));
            for (InstalmentAllocation a : r.instalments()) {
                for (Instalment i : loan) {
                    if (i.line.number() == a.number()) {
                        i.owed = a.remaining();
                        i.paid = i.paid.plus(a.paid().total());
                    }
                }
            }
            overpayment = overpayment.plus(r.overpayment());
        }

        private int daysPastDue(LocalDate d) {
            List<InstalmentDue> due = new ArrayList<>();
            loan.forEach(i -> due.add(new InstalmentDue(i.line.number(), i.line.dueDate(), i.unpaid())));
            return DaysPastDue.compute(new DpdRequest(d, due, request.unpaidTolerance())).daysPastDue();
        }

        private Amount penalty(LocalDate d, int daysLate) {
            PenaltyTerms t = request.penalty();
            if (t == null) {
                return Amount.zero();
            }
            Amount principal = Amount.zero();
            Amount interest = Amount.zero();
            Amount fees = Amount.zero();
            for (Instalment i : loan) {
                if (i.line.dueDate().isBefore(d)) {
                    principal = principal.plus(i.owed.principal());
                    interest = interest.plus(i.owed.interest());
                    fees = fees.plus(i.owed.fees());
                }
            }
            Amount chargedInScope = t.capScope().value() == PenaltyCapScope.LOAN ? charged : target().charged;
            return LatePenalty.charge(new PenaltyRequest(d, new OverdueAmounts(principal, interest, fees), daysLate,
                    chargedInScope, t.graceDays(), t.basis(), t.rate(), t.cap())).penalty();
        }

        /** Attaches a penalty to the oldest instalment with unpaid principal, interest or fees (else the last). */
        private void charge(Amount penalty) {
            if (penalty.value().signum() == 0) {
                return;
            }
            Instalment target = target();
            target.add(Amount.zero(), Amount.zero(), penalty);
            target.charged = target.charged.plus(penalty);
            charged = charged.plus(penalty);
        }

        /** The oldest instalment with unpaid principal, interest or fees, else the last. */
        private Instalment target() {
            Instalment target = loan.getLast();
            for (Instalment i : loan.reversed()) {
                if (i.unpaid().value().signum() > 0) {
                    target = i;
                }
            }
            return target;
        }

        private Instalment nextDueOnOrAfter(LocalDate d) {
            for (Instalment i : loan) {
                if (!i.line.dueDate().isBefore(d)) {
                    return i;
                }
            }
            return null;
        }

        ComponentAmounts owed() {
            Amount interest = Amount.zero();
            Amount fees = Amount.zero();
            Amount penalty = Amount.zero();
            Amount principal = Amount.zero();
            for (Instalment i : loan) {
                interest = interest.plus(i.owed.interest());
                fees = fees.plus(i.owed.fees());
                penalty = penalty.plus(i.owed.penalties());
                principal = principal.plus(i.owed.principal());
            }
            return new ComponentAmounts(interest, fees, penalty, principal);
        }
    }

    private static LoanMathInputException terms(String message) {
        return new LoanMathInputException(LoanMathInputException.INVALID_TERMS, message);
    }
}
