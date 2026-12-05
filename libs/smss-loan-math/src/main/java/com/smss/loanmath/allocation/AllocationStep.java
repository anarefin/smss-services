package com.smss.loanmath.allocation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/**
 * One step of an allocation order: a component of the instalments in one {@link DueBucket}. The order
 * is a list of steps the caller takes from the rule engine (BR-LSV-002, FR-LSV-020); the library holds
 * no default. FR-LSV-020's "fees and penalties" is two steps so the caller decides which comes first.
 * Future instalments offer principal only (prepayment); future interest and fees are never collected.
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public enum AllocationStep {

    OVERDUE_INTEREST(DueBucket.OVERDUE, AllocationComponent.INTEREST),
    OVERDUE_FEES(DueBucket.OVERDUE, AllocationComponent.FEES),
    OVERDUE_PENALTIES(DueBucket.OVERDUE, AllocationComponent.PENALTIES),
    OVERDUE_PRINCIPAL(DueBucket.OVERDUE, AllocationComponent.PRINCIPAL),
    CURRENT_INTEREST(DueBucket.CURRENT, AllocationComponent.INTEREST),
    CURRENT_FEES(DueBucket.CURRENT, AllocationComponent.FEES),
    CURRENT_PENALTIES(DueBucket.CURRENT, AllocationComponent.PENALTIES),
    CURRENT_PRINCIPAL(DueBucket.CURRENT, AllocationComponent.PRINCIPAL),
    /** Principal of future instalments, oldest first: a prepayment (FR-LSV-024 is applied by the caller). */
    FUTURE_PRINCIPAL(DueBucket.FUTURE, AllocationComponent.PRINCIPAL);

    private final DueBucket bucket;
    private final AllocationComponent component;

    AllocationStep(DueBucket bucket, AllocationComponent component) {
        this.bucket = bucket;
        this.component = component;
    }

    /** The instalments this step fills. */
    public DueBucket bucket() {
        return bucket;
    }

    /** The component this step fills. */
    public AllocationComponent component() {
        return component;
    }
}
