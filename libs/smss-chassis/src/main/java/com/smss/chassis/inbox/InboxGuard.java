package com.smss.chassis.inbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.internal.Unimplemented;
import java.util.function.Consumer;

/**
 * Inbox de-duplication for a service's {@code POST /events} controller (§17.1, D-30): records
 * (consumer, event_id, processed_at) and runs the handler in one transaction, with the tenant set from
 * the envelope's mfi_id. A redelivered event_id is a no-op.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-chassis#05")
public interface InboxGuard {

    /**
     * Runs {@code handler} once per (consumer, event_id).
     *
     * @return {@code true} if the handler ran, {@code false} if the event was a redelivery
     */
    boolean handleOnce(String consumer, EventEnvelope envelope, Consumer<EventEnvelope> handler);

    /** Placeholder until smss-chassis#05 ships: every call throws NotYetImplementedException. */
    static InboxGuard unimplemented() {
        return Unimplemented.of(InboxGuard.class, "inbox", "smss-chassis#05");
    }
}
