package com.smss.loanmath.allocation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;

/** A component of an instalment that a payment can be allocated to. Penalties are separate from fees. */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public enum AllocationComponent {

    /** Interest due. */
    INTEREST,

    /** Fees and charges due (not penalties). */
    FEES,

    /** Late penalties charged (FR-LSV-011). */
    PENALTIES,

    /** Principal. */
    PRINCIPAL
}
