package com.smss.chassis.exceptions;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.tenant.TenantContext;
import java.time.Duration;
import java.time.Instant;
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
 * <b>EXPERIMENTAL / provisional</b> until exceptions-recon#01 publishes the exceptions.StatusChanged
 * schema (contracts/CHANGE-REQUESTS.md #4): the event type name and the payload field names
 * {@value #EXCEPTION_ID_FIELD} and {@value #STATUS_FIELD} are guesses and may change in a breaking way
 * in any 0.x release. Do not build on it beyond a feature flag.
 *
 * <p>Consumes exceptions.StatusChanged (exceptions-recon, D-04) for the exceptions this service raised:
 * call {@link #handle} from the {@code POST /events} handler (inside
 * {@link com.smss.chassis.inbox.InboxGuard#handleOnce}, so the tenant and transaction are set). An
 * exception this service did not raise for the event's MFI is ignored. The last status is kept in
 * {@link ExceptionTables#RAISED_EXCEPTION} ({@code status}, {@code status_at}); an older status change
 * arriving late does not overwrite a newer one, but still reaches the callback.
 *
 * <p>exceptions-recon has not published the event's schema yet (contracts/CHANGE-REQUESTS.md #4);
 * the helper reads only {@value #EXCEPTION_ID_FIELD} (the id exception.Raised gave the exception) and
 * {@value #STATUS_FIELD} and hands the whole payload to the callback.
 *
 * <p>Only events whose envelope {@code source} is the configured producer ({@value #DEFAULT_PRODUCER}
 * by default) are accepted, and only when {@code occurred_at} is at most the configured skew
 * ({@link #DEFAULT_MAX_FUTURE_SKEW} by default) ahead of the service clock; anything else throws
 * {@link IllegalArgumentException}, so a forged or far-future event cannot pin the stored status.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#10")
public final class ExceptionStatusHandler {

    /** EXPERIMENTAL (provisional name, CHANGE-REQUESTS #4): event type expected from exceptions-recon (D-04, §18.4). */
    public static final String STATUS_CHANGED = "exceptions.StatusChanged";

    /** EXPERIMENTAL (provisional, CHANGE-REQUESTS #4): payload field with the exception_id of the matching exception.Raised. */
    public static final String EXCEPTION_ID_FIELD = "exception_id";

    /** EXPERIMENTAL (provisional, CHANGE-REQUESTS #4): payload field with the new status. */
    public static final String STATUS_FIELD = "status";

    private static final String FIND = "SELECT type, source_record_type, source_record_id FROM "
            + ExceptionTables.RAISED_EXCEPTION + " WHERE exception_id = ?";

    private static final String UPDATE = "UPDATE " + ExceptionTables.RAISED_EXCEPTION
            + " SET status = ?, status_at = ? WHERE exception_id = ? AND (status_at IS NULL OR status_at <= ?)";

    /** The only accepted envelope {@code source} by default (D-04). */
    public static final String DEFAULT_PRODUCER = "exceptions-recon";

    /** [Default] how far {@code occurred_at} may be ahead of the service clock; configurable. */
    public static final Duration DEFAULT_MAX_FUTURE_SKEW = Duration.ofMinutes(5);

    private final JdbcTemplate jdbc;
    private final SmssClock clock;
    private final String producer;
    private final Duration maxFutureSkew;

    /**
     * A handler on the real clock with the defaults.
     *
     * @param dataSource the service's tenant-scoped {@code DataSource} (the inbox's)
     * @deprecated uses {@link SmssClock#system()}, which ignores simulated time (SIM-007); pass the
     *             service's clock with {@link #ExceptionStatusHandler(DataSource, SmssClock)}
     */
    @Deprecated
    public ExceptionStatusHandler(DataSource dataSource) {
        this(dataSource, SmssClock.system());
    }

    /** A handler accepting {@value #DEFAULT_PRODUCER} with {@link #DEFAULT_MAX_FUTURE_SKEW}. */
    public ExceptionStatusHandler(DataSource dataSource, SmssClock clock) {
        this(dataSource, clock, DEFAULT_PRODUCER, DEFAULT_MAX_FUTURE_SKEW);
    }

    /**
     * @param dataSource    the service's tenant-scoped {@code DataSource} (the inbox's)
     * @param clock         the service clock {@code occurred_at} is checked against (SIM-007)
     * @param producer      the only accepted envelope {@code source}
     * @param maxFutureSkew how far {@code occurred_at} may be ahead of {@code clock} (zero or positive)
     */
    public ExceptionStatusHandler(DataSource dataSource, SmssClock clock, String producer, Duration maxFutureSkew) {
        this.jdbc = new JdbcTemplate(Objects.requireNonNull(dataSource, "dataSource"));
        this.clock = Objects.requireNonNull(clock, "clock");
        this.producer = Objects.requireNonNull(producer, "producer");
        if (producer.isBlank()) {
            throw new IllegalArgumentException("producer must not be blank");
        }
        this.maxFutureSkew = Objects.requireNonNull(maxFutureSkew, "maxFutureSkew");
        if (maxFutureSkew.isNegative()) {
            throw new IllegalArgumentException("maxFutureSkew must not be negative: " + maxFutureSkew);
        }
    }

    /**
     * Records the status and calls {@code onChange} when the event is about an exception this service
     * raised for the current MFI.
     *
     * @return {@code true} if it was this service's exception, {@code false} if the event was ignored
     * @throws IllegalArgumentException when the event is not exceptions.StatusChanged, its source is not
     *                                  the configured producer, its occurred_at is further ahead of the
     *                                  clock than the configured skew, or its payload lacks a UUID
     *                                  {@value #EXCEPTION_ID_FIELD} or a {@value #STATUS_FIELD}
     * @throws com.smss.chassis.tenant.MissingTenantException without a tenant
     */
    public boolean handle(EventEnvelope envelope, Consumer<ExceptionStatusChange> onChange) {
        Objects.requireNonNull(envelope, "envelope");
        Objects.requireNonNull(onChange, "onChange");
        if (!STATUS_CHANGED.equals(envelope.eventType())) {
            throw new IllegalArgumentException("not " + STATUS_CHANGED + ": " + envelope.eventType());
        }
        if (!producer.equals(envelope.source())) {
            throw new IllegalArgumentException(STATUS_CHANGED + " accepted only from " + producer + ", not from "
                    + envelope.source());
        }
        Instant latest = clock.now().plus(maxFutureSkew);
        if (envelope.occurredAt().isAfter(latest)) {
            throw new IllegalArgumentException(STATUS_CHANGED + " occurred_at " + envelope.occurredAt()
                    + " is more than " + maxFutureSkew + " ahead of the clock");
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
