package com.smss.loanmath.allocation;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;

/**
 * An amount per instalment component. Penalties are their own component, never part of fees.
 *
 * @param interest interest
 * @param fees fees and charges
 * @param penalties late penalties
 * @param principal principal
 */
@Api(stability = Stability.STABLE, since = "0.8.0", ticket = "smss-loan-math#08")
public record ComponentAmounts(Amount interest, Amount fees, Amount penalties, Amount principal) {

    /** The amount of one component. */
    public Amount of(AllocationComponent component) {
        return switch (component) {
            case INTEREST -> interest;
            case FEES -> fees;
            case PENALTIES -> penalties;
            case PRINCIPAL -> principal;
        };
    }

    /** Sum of the four components. */
    public Amount total() {
        return interest.plus(fees).plus(penalties).plus(principal);
    }
}
