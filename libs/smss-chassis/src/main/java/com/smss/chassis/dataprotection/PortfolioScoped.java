package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.UUID;

/**
 * A response record that belongs to one field officer's portfolio (FR-SHR-091), for
 * {@link PortfolioMembership#byOfficer()}.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#14")
public interface PortfolioScoped {

    /** User id (token subject) of the officer whose portfolio holds the record, or {@code null} if none. */
    UUID portfolioOfficerId();
}
