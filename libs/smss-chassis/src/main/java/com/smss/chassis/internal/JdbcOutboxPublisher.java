package com.smss.chassis.internal;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.outbox.OutboxMessage;
import com.smss.chassis.outbox.OutboxPublisher;
import com.smss.chassis.outbox.OutboxTables;
import com.smss.chassis.tenant.TenantContext;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Not public API. {@link OutboxPublisher#jdbc}: the outbox row joins the caller's transaction. */
public final class JdbcOutboxPublisher implements OutboxPublisher {

    private static final String NEXT_SEQ = "INSERT INTO " + OutboxTables.AGGREGATE_SEQ
            + " (mfi_id, aggregate_id, last_seq) VALUES (?, ?, 1)"
            + " ON CONFLICT (mfi_id, aggregate_id) DO UPDATE SET last_seq = " + OutboxTables.AGGREGATE_SEQ + ".last_seq + 1"
            + " RETURNING last_seq";

    private static final String INSERT = "INSERT INTO " + OutboxTables.OUTBOX
            + " (id, mfi_id, aggregate_type, aggregate_id, aggregate_seq, event_type, event_version, source,"
            + " occurred_at, value_date, correlation_id, payload)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb))";

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;
    private final String source;
    private final SmssClock clock;
    private final ObjectMapper json;
    private final Supplier<String> correlationId;

    public JdbcOutboxPublisher(DataSource dataSource, String source, SmssClock clock, ObjectMapper json,
            Supplier<String> correlationId) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.source = Objects.requireNonNull(source, "source");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.json = Objects.requireNonNull(json, "json");
        this.correlationId = Objects.requireNonNull(correlationId, "correlationId");
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public EventEnvelope publish(OutboxMessage message) {
        Objects.requireNonNull(message, "message");
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.hasResource(dataSource)) {
            throw new IllegalStateException("The outbox row must be written in the caller's transaction (D-30): "
                    + "call publish from a @Transactional service method whose transaction manager uses this DataSource");
        }
        if (message.aggregateSeq() != 0) {
            throw new IllegalArgumentException("aggregate_seq is assigned by the outbox publisher; leave it 0");
        }
        UUID mfiId = TenantContext.require();
        JsonNode payload = json.valueToTree(message.payload());
        if (payload == null || !payload.isObject()) {
            throw new IllegalArgumentException("payload must serialise to a JSON object: " + message.eventType());
        }
        // PostgreSQL keeps microseconds: the returned envelope equals the stored row.
        Instant occurredAt = clock.now().truncatedTo(ChronoUnit.MICROS);
        UUID eventId = UuidV7.next(occurredAt);
        // Validates event_type, source and version before the sequence is taken.
        new EventEnvelope(eventId, message.eventType(), message.eventVersion(), mfiId, source, message.aggregateId(),
                1, occurredAt, message.valueDate(), null, message.payload());

        Long seq = jdbc.queryForObject(NEXT_SEQ, Long.class, mfiId, message.aggregateId());
        long aggregateSeq = Objects.requireNonNull(seq, "aggregate_seq");
        String correlation = correlationId.get();
        jdbc.update(INSERT, eventId, mfiId, message.aggregateType(), message.aggregateId(), aggregateSeq,
                message.eventType(), message.eventVersion(), source, OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC),
                message.valueDate(), correlation,
                json.writeValueAsString(payload));
        return new EventEnvelope(eventId, message.eventType(), message.eventVersion(), mfiId, source,
                message.aggregateId(), aggregateSeq, occurredAt, message.valueDate(), correlation, message.payload());
    }

    @Override
    public String toString() {
        return "JdbcOutboxPublisher[" + source + "]";
    }
}
