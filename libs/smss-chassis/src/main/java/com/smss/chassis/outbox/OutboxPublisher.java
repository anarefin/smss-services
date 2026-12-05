package com.smss.chassis.outbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.internal.Unimplemented;

/**
 * Writes an outbox row in the caller's transaction (D-30): call it from the same
 * {@code @Transactional} service method that saves the entity. Debezium CDC (cdc-relay) publishes
 * the row. Publishing outside an active transaction is refused.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-chassis#04")
public interface OutboxPublisher {

    /** Writes the outbox row and returns the full envelope it stored. */
    EventEnvelope publish(OutboxMessage message);

    /** Placeholder until smss-chassis#04 ships: every call throws NotYetImplementedException. */
    static OutboxPublisher unimplemented() {
        return Unimplemented.of(OutboxPublisher.class, "outbox", "smss-chassis#04");
    }
}
