package com.smss.loanmath.recalculation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/**
 * Component an adjustment applies to. The first two are income for the replayed days (sum recomputed −
 * sum posted); the {@code *_DUE} ones are the change in what the loan still owes at the end of the last
 * processed date, the new payment's allocation included; OVERPAYMENT is the change in money left unapplied.
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#09")
public enum AdjustmentComponent {

    /** Interest accrual posted for the replayed days (§15.2, true-ups included). */
    INTEREST_ACCRUED,

    /** Late penalty charged for the replayed days. */
    PENALTY,

    /** Principal still owed. */
    PRINCIPAL_DUE,

    /** Interest still owed. */
    INTEREST_DUE,

    /** Fees still owed (not penalties). */
    FEE_DUE,

    /** Penalties still owed (charged minus paid). */
    PENALTY_DUE,

    /** Money not applied to the loan, a customer liability (FR-LSV-023). */
    OVERPAYMENT
}
