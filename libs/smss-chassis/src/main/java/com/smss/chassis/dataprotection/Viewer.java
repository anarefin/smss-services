package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Who is looking at a record, for masking (FR-SHR-091).
 *
 * @param roles         Keycloak roles of the caller
 * @param ownPortfolio  whether the record belongs to the caller's own portfolio
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#14")
public record Viewer(UUID userId, Set<String> roles, boolean ownPortfolio) {

    public Viewer {
        Objects.requireNonNull(userId, "userId");
        roles = Set.copyOf(roles);
    }
}
