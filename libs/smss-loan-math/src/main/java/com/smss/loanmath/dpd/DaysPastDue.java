package com.smss.loanmath.dpd;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * §15.4 days past due: entry point. Used by loan-servicing, collections, migration-service and the DFA port.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 *
 * <p>DPD = max(0, as-of date − due date of the oldest instalment with unpaid amount &gt; τ).
 * <ul>
 *   <li><b>End-of-day semantics.</b> The calculation is for the end of the as-of day: each
 *       instalment's {@code unpaid} must already reflect all same-day receipts (every receipt of
 *       the as-of day is applied before DPD is computed). The library does not apply receipts.</li>
 *   <li><b>Unpaid tolerance τ</b> ({@link DpdRequest#unpaidTolerance()}): caller-supplied from the rule
 *       engine, [Default] TZS 0; the SRS lets an MFI set it up to TZS 1,000 to ignore rounding
 *       residues. An instalment whose unpaid residue is ≤ τ is ignored and the next oldest unpaid
 *       instalment drives DPD. τ above TZS 1,000 or below zero is rejected with
 *       {@link LoanMathInputException#INVALID_PARAMETER}.</li>
 *   <li>"Oldest" is the earliest due date (ties: lowest instalment number); the list may be in any order.
 *       Instalments not yet due count only if they are the oldest unpaid one, which gives DPD 0.</li>
 *   <li>When DPD is 0 (nothing unpaid above τ, or the oldest such instalment is not yet past due),
 *       {@code oldestUnpaidInstalment} is null.</li>
 *   <li><b>Group loans:</b> BR-LSV-004 is <i>not</i> applied here. This function computes the DPD of
 *       one loan; loan-servicing applies BR-LSV-004 on top for group loans.</li>
 * </ul>
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#04")
public final class DaysPastDue {

    /**
     * §15.4: "an MFI may set up to TZS 1,000" – the SRS bound on the unpaid tolerance τ, not τ itself
     * (τ is always the caller's rule value). A larger τ is rejected. Since 0.11.0.
     */
    public static final Amount MAX_UNPAID_TOLERANCE = Amount.of(1_000);

    private DaysPastDue() {
    }

    /**
     * Days past due as of the end of a day.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_PARAMETER} if τ is missing,
     *         negative or above TZS 1,000; {@link LoanMathInputException#INVALID_TERMS} for a missing
     *         as-of date, due date or unpaid amount, a negative unpaid amount, or a DPD
     *         beyond the int range
     */
    public static DpdResult compute(DpdRequest request) {
        Amount tau = tolerance(request.unpaidTolerance());
        if (request.asOf() == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS, "as-of date is required");
        }
        InstalmentDue oldest = null;
        for (InstalmentDue i : request.instalments()) {
            validate(i);
            if (i.unpaid().compareTo(tau) > 0 && (oldest == null || isOlder(i, oldest))) {
                oldest = i;
            }
        }
        List<RuleValue<?>> used = List.of(request.unpaidTolerance());
        if (oldest == null || !oldest.dueDate().isBefore(request.asOf())) {
            return new DpdResult(0, null, used);
        }
        long days = ChronoUnit.DAYS.between(oldest.dueDate(), request.asOf());
        if (days > Integer.MAX_VALUE) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "days past due " + days + " exceeds the int range");
        }
        return new DpdResult((int) days, oldest.number(), used);
    }

    private static Amount tolerance(RuleValue<Amount> rule) {
        if (rule == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "unpaid tolerance τ is required (rule engine value, [Default] TZS 0)");
        }
        Amount tau = rule.value();
        if (tau.value().signum() < 0 || tau.compareTo(MAX_UNPAID_TOLERANCE) > 0) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "unpaid tolerance τ must be between TZS 0 and TZS 1,000 (§15.4), was " + tau
                            + " from rule " + rule.ruleKey() + " v" + rule.ruleVersion());
        }
        return tau;
    }

    private static void validate(InstalmentDue i) {
        if (i.dueDate() == null || i.unpaid() == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "every instalment needs a due date and an unpaid amount");
        }
        if (i.unpaid().value().signum() < 0) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "unpaid amount of instalment " + i.number() + " must not be negative, was " + i.unpaid());
        }
    }

    private static boolean isOlder(InstalmentDue a, InstalmentDue b) {
        int byDate = a.dueDate().compareTo(b.dueDate());
        return byDate < 0 || (byDate == 0 && a.number() < b.number());
    }
}
