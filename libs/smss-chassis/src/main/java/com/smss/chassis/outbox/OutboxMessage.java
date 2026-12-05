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
}
