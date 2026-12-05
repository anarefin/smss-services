package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.auth.CallerIdentity;

/**
 * Decides whether a response record belongs to the caller's own portfolio (FR-SHR-091). A service
 * supplies its own when ownership is not carried on the record itself.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#14")
@FunctionalInterface
public interface PortfolioMembership {

    /** {@code true} when {@code record} is in {@code caller}'s own portfolio. */
    boolean isOwnPortfolio(CallerIdentity caller, Object record);

    /**
     * Own portfolio when the record is {@link PortfolioScoped} and its officer id equals the caller's
     * token subject.
     */
    static PortfolioMembership byOfficer() {
        return (caller, record) -> record instanceof PortfolioScoped scoped
                && scoped.portfolioOfficerId() != null
                && scoped.portfolioOfficerId().toString().equalsIgnoreCase(caller.subject());
    }

    /** No record is ever in anyone's own portfolio. */
    static PortfolioMembership none() {
        return (caller, record) -> false;
    }
}
