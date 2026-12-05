package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.auth.CallerIdentity;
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

    /** User id of a viewer without a user (no caller, or a subject that is not a UUID). */
    public static final UUID NO_USER = new UUID(0L, 0L);

    /**
     * Viewer with no roles and no portfolio: audit records, logs and callers without a verified token
     * see personal data as the policy's {@code default} allows.
     */
    public static final Viewer NOBODY = new Viewer(NO_USER, Set.of(), false);

    public Viewer {
        Objects.requireNonNull(userId, "userId");
        roles = Set.copyOf(roles);
    }

    /** Viewer for a verified caller: its roles, user id from the token subject ({@link #NO_USER} if not a UUID). */
    public static Viewer of(CallerIdentity caller, boolean ownPortfolio) {
        UUID user;
        try {
            user = UUID.fromString(caller.subject());
        } catch (IllegalArgumentException e) {
            user = NO_USER;
        }
        return new Viewer(user, caller.roles(), ownPortfolio);
    }
}
