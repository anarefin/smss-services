package com.smss.chassis.internal;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.exceptions.ExceptionPublisher;
import com.smss.chassis.exceptions.RaisedException;
import com.smss.chassis.inbox.EventsEndpoint;
import com.smss.chassis.inbox.GapPolicy;
import com.smss.chassis.inbox.InboxTables;
import com.smss.chassis.inbox.OrderedInbox;
import com.smss.chassis.tenant.TenantContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Not public API. {@link OrderedInbox#jdbc}: §18.3 per-aggregate ordering with a gap timeout (OI-17). */
public final class JdbcOrderedInbox implements OrderedInbox {

    private static final String RECORD = "INSERT INTO " + InboxTables.INBOX
            + " (mfi_id, consumer, event_id, processed_at) VALUES (?, ?, ?, ?)"
            + " ON CONFLICT (mfi_id, consumer, event_id) DO NOTHING";
    private static final String STATE_INIT = "INSERT INTO " + InboxTables.AGGREGATE_SEQ
            + " (mfi_id, consumer, aggregate_id, last_seq) VALUES (?, ?, ?, 0)"
            + " ON CONFLICT (mfi_id, consumer, aggregate_id) DO NOTHING";
    private static final String STATE_LOCK = "SELECT last_seq FROM " + InboxTables.AGGREGATE_SEQ
            + " WHERE consumer = ? AND aggregate_id = ? FOR UPDATE";
    private static final String STATE_SET = "UPDATE " + InboxTables.AGGREGATE_SEQ
            + " SET last_seq = ? WHERE consumer = ? AND aggregate_id = ?";
    private static final String PARK = "INSERT INTO " + InboxTables.PARKED
            + " (mfi_id, consumer, event_id, aggregate_id, aggregate_seq, envelope, parked_at)"
            + " VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), ?)";
    private static final String NEXT_PARKED = "SELECT event_id, envelope::text, exception_id FROM " + InboxTables.PARKED
            + " WHERE consumer = ? AND aggregate_id = ? AND aggregate_seq = ? ORDER BY parked_at LIMIT 1 FOR UPDATE";
    private static final String UNPARK = "DELETE FROM " + InboxTables.PARKED + " WHERE consumer = ? AND event_id = ?";
    private static final String EXPIRED = "SELECT mfi_id, consumer, event_id FROM " + InboxTables.PARKED
            + " WHERE exception_id IS NULL AND parked_at < CAST(? AS timestamptz) ORDER BY parked_at";
    private static final String LOCK_EXPIRED = "SELECT p.envelope::text, p.parked_at, s.last_seq FROM "
            + InboxTables.PARKED + " p JOIN " + InboxTables.AGGREGATE_SEQ + " s"
            + " ON s.mfi_id = p.mfi_id AND s.consumer = p.consumer AND s.aggregate_id = p.aggregate_id"
            + " WHERE p.consumer = ? AND p.event_id = ? AND p.exception_id IS NULL AND p.parked_at < ?"
            + " FOR UPDATE OF p";
    private static final String MARK_ESCALATED = "UPDATE " + InboxTables.PARKED
            + " SET exception_id = ? WHERE consumer = ? AND event_id = ?";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final SmssClock clock;
    private final ExceptionPublisher exceptions;
    private final GapPolicy policy;

    public JdbcOrderedInbox(DataSource dataSource, PlatformTransactionManager transactionManager, SmssClock clock,
            ExceptionPublisher exceptions, GapPolicy policy) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.tx = new TransactionTemplate(Objects.requireNonNull(transactionManager, "transactionManager"));
        this.clock = Objects.requireNonNull(clock, "clock");
        this.exceptions = Objects.requireNonNull(exceptions, "exceptions");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public Delivery handleInOrder(String consumer, EventEnvelope envelope, Consumer<EventEnvelope> handler) {
        Objects.requireNonNull(consumer, "consumer");
        Objects.requireNonNull(envelope, "envelope");
        Objects.requireNonNull(handler, "handler");
        if (consumer.isBlank()) {
            throw new IllegalArgumentException("consumer must not be blank");
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("handleInOrder starts and commits its own transaction so that the 2xx "
                    + "answer follows the inbox commit (D-30): do not call it inside a transaction");
        }
        return TenantContext.callAs(envelope.mfiId(), () -> tx.execute(status -> {
            if (!TransactionSynchronizationManager.hasResource(dataSource)) {
                throw new IllegalStateException("The inbox transaction manager must manage the inbox DataSource "
                        + "(the service's tenant-scoped DataSource)");
            }
            OffsetDateTime now = now();
            if (jdbc.update(RECORD, envelope.mfiId(), consumer, envelope.eventId(), now) == 0) {
                return Delivery.DUPLICATE;
            }
            jdbc.update(STATE_INIT, envelope.mfiId(), consumer, envelope.aggregateId());
            long last = Objects.requireNonNull(
                    jdbc.queryForObject(STATE_LOCK, Long.class, consumer, envelope.aggregateId()), "last_seq");
            long seq = envelope.aggregateSeq();
            if (seq <= last) {
                exceptions.raise(sequenceException(GapPolicy.STALE_EXCEPTION_TYPE, consumer, envelope,
                        "aggregate_seq " + seq + " was already processed (last " + last + ")"));
                return Delivery.STALE;
            }
            if (seq > last + 1) {
                jdbc.update(PARK, envelope.mfiId(), consumer, envelope.eventId(), envelope.aggregateId(), seq,
                        JSON.writeValueAsString(wire(envelope)), now);
                return Delivery.PARKED;
            }
            handler.accept(envelope);
            last = drain(consumer, envelope.aggregateId(), seq, handler);
            jdbc.update(STATE_SET, last, consumer, envelope.aggregateId());
            return Delivery.PROCESSED;
        }));
    }

    /** Processes the held events that now follow {@code last}, in order; returns the new last aggregate_seq. */
    private long drain(String consumer, String aggregateId, long last, Consumer<EventEnvelope> handler) {
        while (true) {
            long next = last + 1;
            List<Object[]> held = jdbc.query(NEXT_PARKED,
                    (rs, i) -> new Object[] {rs.getObject(1, UUID.class), rs.getString(2), rs.getObject(3, UUID.class)},
                    consumer, aggregateId, next);
            if (held.isEmpty()) {
                return last;
            }
            Object[] row = held.getFirst();
            handler.accept(EventsEndpoint.readEnvelope(JSON.readTree((String) row[1])));
            jdbc.update(UNPARK, consumer, row[0]);
            if (row[2] != null) {
                exceptions.resolve((UUID) row[2], "Sequence gap filled; event processed in order", null);
            }
            last = next;
        }
    }

    @Override
    public int escalateExpiredGaps() {
        if (TenantContext.current().isPresent()) {
            throw new IllegalStateException("The gap sweep runs without a tenant: it spans all MFIs of the schema");
        }
        Instant cutoff = clock.now().minus(policy.gapTimeout());
        int raised = 0;
        for (Object[] held : expired(cutoff)) {
            UUID mfiId = (UUID) held[0];
            String consumer = (String) held[1];
            UUID eventId = (UUID) held[2];
            Boolean escalated = TenantContext.callAs(mfiId, () -> tx.execute(status -> escalate(consumer, eventId, cutoff)));
            if (Boolean.TRUE.equals(escalated)) {
                raised++;
            }
        }
        return raised;
    }

    private boolean escalate(String consumer, UUID eventId, Instant cutoff) {
        List<Object[]> rows = jdbc.query(LOCK_EXPIRED,
                (rs, i) -> new Object[] {rs.getString(1), rs.getObject(2, OffsetDateTime.class), rs.getLong(3)},
                consumer, eventId, OffsetDateTime.ofInstant(cutoff, ZoneOffset.UTC));
        if (rows.isEmpty()) {
            return false; // processed or escalated meanwhile
        }
        Object[] row = rows.getFirst();
        EventEnvelope envelope = EventsEndpoint.readEnvelope(JSON.readTree((String) row[0]));
        UUID exceptionId = exceptions.raise(sequenceException(GapPolicy.GAP_EXCEPTION_TYPE, consumer, envelope,
                "waiting since " + ((OffsetDateTime) row[1]).toInstant() + " for aggregate_seq " + ((Long) row[2] + 1)));
        jdbc.update(MARK_ESCALATED, exceptionId, consumer, eventId);
        return true;
    }

    private List<Object[]> expired(Instant cutoff) {
        List<Object[]> out = new ArrayList<>();
        try (Connection c = dataSource.getConnection()) {
            boolean autoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                try (PreparedStatement set = c.prepareStatement("SELECT set_config(?, ?, true)")) {
                    set.setString(1, InboxTables.GAP_BEFORE_SETTING);
                    set.setString(2, cutoff.toString());
                    set.execute();
                }
                try (PreparedStatement ps = c.prepareStatement(EXPIRED)) {
                    ps.setString(1, cutoff.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            out.add(new Object[] {rs.getObject(1, UUID.class), rs.getString(2), rs.getObject(3, UUID.class)});
                        }
                    }
                }
                c.commit();
                return out;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("gap sweep failed: " + e.getMessage(), e);
        }
    }

    private RaisedException sequenceException(String type, String consumer, EventEnvelope envelope, String why) {
        return new RaisedException(type, policy.severity(), "event", envelope.eventId().toString(), null,
                policy.ownerRole(), policy.sla(), consumer + ": " + envelope.eventType() + " from " + envelope.source()
                        + ", aggregate " + envelope.aggregateId() + ", aggregate_seq " + envelope.aggregateSeq() + ": " + why);
    }

    private static JsonNode wire(EventEnvelope envelope) {
        return JSON.valueToTree(envelope.toWireMap());
    }

    private OffsetDateTime now() {
        return OffsetDateTime.ofInstant(clock.now().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
    }

    @Override
    public String toString() {
        return "JdbcOrderedInbox[" + policy.gapTimeout() + "]";
    }
}
