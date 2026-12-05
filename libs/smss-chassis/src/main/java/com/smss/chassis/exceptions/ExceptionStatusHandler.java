package com.smss.chassis.exceptions;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.tenant.TenantContext;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

/**
 * Consumes exceptions.StatusChanged (exceptions-recon, D-04) for the exceptions this service raised:
 * call {@link #handle} from the {@code POST /events} handler (inside
 * {@link com.smss.chassis.inbox.InboxGuard#handleOnce}, so the tenant and transaction are set). An
 * exception this service did not raise for the event's MFI is ignored. The last status is kept in
 * {@link ExceptionTables#RAISED_EXCEPTION} ({@code status}, {@code status_at}); an older status change
 * arriving late does not overwrite a newer one, but still reaches the callback.
 *
 * <p>exceptions-recon has not published the event's schema yet (contracts/CHANGE-REQUESTS.md #4);
 * the helper reads only {@value #EXCEPTION_ID_FIELD} (the id exception.Raised gave the exception) and
 * {@value #STATUS_FIELD} and hands the whole payload to the callback.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#10")
public final class ExceptionStatusHandler {

    /** Event type published by exceptions-recon (D-04, §18.4). */
    public static final String STATUS_CHANGED = "exceptions.StatusChanged";

    /** Payload field with the exception_id of the matching exception.Raised. */
    public static final String EXCEPTION_ID_FIELD = "exception_id";

    /** Payload field with the new status. */
    public static final String STATUS_FIELD = "status";

    private static final String FIND = "SELECT type, source_record_type, source_record_id FROM "
            + ExceptionTables.RAISED_EXCEPTION + " WHERE exception_id = ?";

    private static final String UPDATE = "UPDATE " + ExceptionTables.RAISED_EXCEPTION
            + " SET status = ?, status_at = ? WHERE exception_id = ? AND (status_at IS NULL OR status_at <= ?)";

    private final JdbcTemplate jdbc;

    /** @param dataSource the service's tenant-scoped {@code DataSource} (the inbox's) */
    public ExceptionStatusHandler(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(Objects.requireNonNull(dataSource, "dataSource"));
    }

    /**
     * Records the status and calls {@code onChange} when the event is about an exception this service
     * raised for the current MFI.
     *
     * @return {@code true} if it was this service's exception, {@code false} if the event was ignored
     * @throws IllegalArgumentException when the event is not exceptions.StatusChanged or its payload
     *                                  lacks a UUID {@value #EXCEPTION_ID_FIELD} or a {@value #STATUS_FIELD}
     * @throws com.smss.chassis.tenant.MissingTenantException without a tenant
     */
    public boolean handle(EventEnvelope envelope, Consumer<ExceptionStatusChange> onChange) {
        Objects.requireNonNull(envelope, "envelope");
        Objects.requireNonNull(onChange, "onChange");
        if (!STATUS_CHANGED.equals(envelope.eventType())) {
            throw new IllegalArgumentException("not " + STATUS_CHANGED + ": " + envelope.eventType());
        }
        if (!(envelope.payload() instanceof JsonNode payload)) {
            throw new IllegalArgumentException("payload must be a JSON tree (consumer side)");
        }
        UUID exceptionId = UUID.fromString(text(payload, EXCEPTION_ID_FIELD));
        String status = text(payload, STATUS_FIELD);
        TenantContext.require();
        List<String[]> rows = jdbc.query(FIND, (rs, i) -> new String[] {rs.getString(1), rs.getString(2), rs.getString(3)},
                exceptionId);
        if (rows.isEmpty()) {
            return false;
        }
        OffsetDateTime at = OffsetDateTime.ofInstant(envelope.occurredAt(), ZoneOffset.UTC);
        jdbc.update(UPDATE, status, at, exceptionId, at);
        String[] row = rows.getFirst();
        onChange.accept(new ExceptionStatusChange(exceptionId, status, row[0], row[1], row[2], envelope.occurredAt(),
                payload));
        return true;
    }

    private static String text(JsonNode payload, String field) {
        JsonNode node = payload.get(field);
        if (node == null || !node.isString() || node.stringValue().isBlank()) {
            throw new IllegalArgumentException(STATUS_CHANGED + " payload needs a string " + field);
        }
        return node.stringValue();
    }
}
