package com.smss.chassis.outbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.time.LocalDate;
import java.util.Objects;

/**
 * What a service hands the {@link OutboxPublisher}; the publisher adds event_id, mfi_id (from the
 * tenant context), source, occurred_at (from the chassis clock) and correlation_id to form the
 * §18.3 envelope.
 *
 * @param aggregateType §17.1 outbox column, for example "loan"
 * @param aggregateSeq  always 0: {@link OutboxPublisher#publish} assigns the sequence
 * @param valueDate     business value date, or {@code null}
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public record OutboxMessage(
        String eventType,
        int eventVersion,
        String aggregateType,
        String aggregateId,
        long aggregateSeq,
        LocalDate valueDate,
        Object payload) {

    public OutboxMessage {
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(aggregateType, "aggregateType");
        Objects.requireNonNull(aggregateId, "aggregateId");
        Objects.requireNonNull(payload, "payload");
    }

    /**
     * A message whose {@code aggregate_seq} the publisher assigns (since 0.3.0). The publisher
     * refuses a message with a non-zero {@code aggregateSeq}: the sequence is gap-free only when the
     * publisher numbers every event of the aggregate.
     */
    public OutboxMessage(String eventType, int eventVersion, String aggregateType, String aggregateId,
            LocalDate valueDate, Object payload) {
        this(eventType, eventVersion, aggregateType, aggregateId, 0, valueDate, payload);
    }
}
