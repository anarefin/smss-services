package com.smss.chassis.exceptions;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.Unimplemented;
import java.util.UUID;

/**
 * Raises and resolves exceptions through the service's outbox in the caller's transaction (D-04):
 * exception.Raised / exception.Resolved, schemas in {@code contracts/smss-chassis/events/}.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-chassis#10")
public interface ExceptionPublisher {

    /** Publishes exception.Raised and returns its exception_id. */
    UUID raise(RaisedException exception);

    /**
     * Publishes exception.Resolved for an exception this service raised.
     *
     * @param resolvedBy user id, or {@code null} for an automatic resolution
     */
    void resolve(UUID exceptionId, String resolution, UUID resolvedBy);

    /** Placeholder until smss-chassis#10 ships: every call throws NotYetImplementedException. */
    static ExceptionPublisher unimplemented() {
        return Unimplemented.of(ExceptionPublisher.class, "exception events", "smss-chassis#10");
    }
}
