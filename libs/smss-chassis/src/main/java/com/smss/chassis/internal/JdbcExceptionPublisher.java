package com.smss.chassis.internal;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.event.EventTypes;
import com.smss.chassis.exceptions.ExceptionPublisher;
import com.smss.chassis.exceptions.ExceptionTables;
import com.smss.chassis.exceptions.RaisedException;
import com.smss.chassis.outbox.OutboxMessage;
import com.smss.chassis.outbox.OutboxPublisher;
import com.smss.chassis.tenant.TenantContext;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Not public API. {@link ExceptionPublisher#outbox}: exception events through the service's outbox. */
public final class JdbcExceptionPublisher implements ExceptionPublisher {

    /** Outbox aggregate_type of exception events; the aggregate_id is the exception_id. */
    static final String AGGREGATE_TYPE = "exception";

    private static final Pattern SOURCE = Pattern.compile("^[a-z][a-z0-9-]*$");

    private static final String INSERT = "INSERT INTO " + ExceptionTables.RAISED_EXCEPTION
            + " (mfi_id, exception_id, type, source_service, source_record_type, source_record_id, raised_at)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?)";

    private static final String LOCK = "SELECT type, source_service, source_record_type, source_record_id,"
            + " resolved_at IS NOT NULL FROM " + ExceptionTables.RAISED_EXCEPTION
            + " WHERE exception_id = ? FOR UPDATE";

    private static final String MARK_RESOLVED = "UPDATE " + ExceptionTables.RAISED_EXCEPTION
            + " SET resolved_at = ? WHERE exception_id = ?";

    private final DataSource dataSource;
    private final OutboxPublisher outbox;
    private final String sourceService;
    private final SmssClock clock;
    private final JdbcTemplate jdbc;

    public JdbcExceptionPublisher(DataSource dataSource, OutboxPublisher outbox, String sourceService, SmssClock clock) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.outbox = Objects.requireNonNull(outbox, "outbox");
        this.sourceService = Objects.requireNonNull(sourceService, "sourceService");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (!SOURCE.matcher(sourceService).matches()) {
            throw new IllegalArgumentException("sourceService must be a package name: " + sourceService);
        }
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public UUID raise(RaisedException exception) {
        Objects.requireNonNull(exception, "exception");
        requireTransaction();
        if (exception.sla().getNano() != 0) {
            throw new IllegalArgumentException("sla must be whole seconds (ISO-8601 duration in exception.Raised): "
                    + exception.sla());
        }
        UUID mfiId = TenantContext.require();
        UUID exceptionId = UuidV7.next(clock.now());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("exception_id", exceptionId.toString());
        payload.put("type", exception.type());
        payload.put("severity", exception.severity().wireValue());
        payload.put("source_service", sourceService);
        payload.put("source_record", sourceRecord(exception.sourceRecordType(), exception.sourceRecordId()));
        payload.put("branch_id", exception.branchId() == null ? null : exception.branchId().toString());
        payload.put("owner_role", exception.ownerRole());
        payload.put("sla", exception.sla().toString());
        payload.put("detail", exception.detail());
        EventEnvelope raised = outbox.publish(new OutboxMessage(EventTypes.EXCEPTION_RAISED, 1, AGGREGATE_TYPE,
                exceptionId.toString(), null, payload));
        jdbc.update(INSERT, mfiId, exceptionId, exception.type(), sourceService, exception.sourceRecordType(),
                exception.sourceRecordId(), OffsetDateTime.ofInstant(raised.occurredAt(), ZoneOffset.UTC));
        return exceptionId;
    }

    @Override
    public void resolve(UUID exceptionId, String resolution, UUID resolvedBy) {
        Objects.requireNonNull(exceptionId, "exceptionId");
        requireTransaction();
        TenantContext.require();
        List<Object[]> rows = jdbc.query(LOCK, (rs, i) -> new Object[] {
            rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getBoolean(5)}, exceptionId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("No exception " + exceptionId + " raised by this service for this MFI");
        }
        Object[] row = rows.getFirst();
        if ((Boolean) row[4]) {
            throw new IllegalStateException("Exception " + exceptionId + " is already resolved");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("exception_id", exceptionId.toString());
        payload.put("type", row[0]);
        payload.put("source_service", row[1]);
        payload.put("source_record", sourceRecord((String) row[2], (String) row[3]));
        payload.put("resolution", resolution);
        payload.put("resolved_by", resolvedBy == null ? null : resolvedBy.toString());
        EventEnvelope resolved = outbox.publish(new OutboxMessage(EventTypes.EXCEPTION_RESOLVED, 1, AGGREGATE_TYPE,
                exceptionId.toString(), null, payload));
        jdbc.update(MARK_RESOLVED, OffsetDateTime.ofInstant(resolved.occurredAt(), ZoneOffset.UTC), exceptionId);
    }

    private void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.hasResource(dataSource)) {
            throw new IllegalStateException("Exception events are written in the caller's transaction (D-04, D-30): "
                    + "call from a @Transactional service method whose transaction manager uses this DataSource");
        }
    }

    private static Map<String, Object> sourceRecord(String type, String id) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("type", type);
        record.put("id", id);
        return record;
    }

    @Override
    public String toString() {
        return "JdbcExceptionPublisher[" + sourceService + "]";
    }
}
