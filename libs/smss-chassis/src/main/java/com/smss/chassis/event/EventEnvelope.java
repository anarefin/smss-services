package com.smss.chassis.event;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The §18.3 event envelope (D-30). On the wire the field names are the SRS ones, listed in
 * {@link #WIRE_FIELDS} and in {@code libs/smss-chassis/contracts/events/EventEnvelope.json}; the record
 * components are their camelCase Java names in the same order.
 *
 * @param valueDate     business value date, or {@code null} when the event has none
 * @param correlationId ptx or request id, or {@code null}
 * @param payload       event body: a serialisable object on the producer side, a JSON tree on the
 *                      consumer side
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public record EventEnvelope(
        UUID eventId,
        String eventType,
        int eventVersion,
        UUID mfiId,
        String source,
        String aggregateId,
        long aggregateSeq,
        Instant occurredAt,
        LocalDate valueDate,
        String correlationId,
        Object payload) {

    /** SRS §18.3 wire names, in record-component order. */
    public static final java.util.List<String> WIRE_FIELDS = java.util.List.of(
            "event_id", "event_type", "event_version", "mfi_id", "source", "aggregate_id",
            "aggregate_seq", "occurred_at", "value_date", "correlation_id", "payload");

    private static final Pattern EVENT_TYPE = Pattern.compile("^[a-z][a-zA-Z]*\\.[A-Z][A-Za-z]*$");
    private static final Pattern SOURCE = Pattern.compile("^[a-z][a-z0-9-]*$");

    public EventEnvelope {
        Objects.requireNonNull(eventId, "event_id");
        Objects.requireNonNull(eventType, "event_type");
        Objects.requireNonNull(mfiId, "mfi_id");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(aggregateId, "aggregate_id");
        Objects.requireNonNull(occurredAt, "occurred_at");
        Objects.requireNonNull(payload, "payload");
        if (!EVENT_TYPE.matcher(eventType).matches()) {
            throw new IllegalArgumentException("event_type must be <domain>.<EventName>: " + eventType);
        }
        if (!SOURCE.matcher(source).matches()) {
            throw new IllegalArgumentException("source must be a package name: " + source);
        }
        if (eventVersion < 1) {
            throw new IllegalArgumentException("event_version must be >= 1: " + eventVersion);
        }
        if (aggregateId.isEmpty()) {
            throw new IllegalArgumentException("aggregate_id must not be empty");
        }
        if (aggregateSeq < 0) {
            throw new IllegalArgumentException("aggregate_seq must be >= 0: " + aggregateSeq);
        }
    }

    /** The envelope as a map keyed by the SRS wire names (payload object unchanged). */
    public Map<String, Object> toWireMap() {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("event_id", eventId.toString());
        m.put("event_type", eventType);
        m.put("event_version", eventVersion);
        m.put("mfi_id", mfiId.toString());
        m.put("source", source);
        m.put("aggregate_id", aggregateId);
        m.put("aggregate_seq", aggregateSeq);
        m.put("occurred_at", occurredAt.toString());
        m.put("value_date", valueDate == null ? null : valueDate.toString());
        m.put("correlation_id", correlationId);
        m.put("payload", payload);
        return m;
    }
}
