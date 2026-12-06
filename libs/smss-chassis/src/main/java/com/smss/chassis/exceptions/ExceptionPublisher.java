package com.smss.chassis.exceptions;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.internal.JdbcExceptionPublisher;
import com.smss.chassis.internal.Unimplemented;
import com.smss.chassis.outbox.OutboxPublisher;
import java.util.UUID;
import javax.sql.DataSource;

/**
 * Raises and resolves exceptions through the service's outbox in the caller's transaction (D-04):
 * exception.Raised / exception.Resolved, schemas in {@code libs/smss-chassis/contracts/events/}. Each
 * exception is an outbox aggregate of type {@code exception} whose aggregate_id is the exception_id
 * (Raised is aggregate_seq 1, Resolved 2). The service keeps the exceptions it raised in
 * {@link ExceptionTables#RAISED_EXCEPTION}, which {@link ExceptionStatusHandler} reads.
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-chassis#10")
public interface ExceptionPublisher {

    /**
     * Publishes exception.Raised and returns its exception_id (a new UUID v7).
     *
     * @throws IllegalStateException    without an active Spring transaction on the publisher's {@code DataSource}
     * @throws com.smss.chassis.tenant.MissingTenantException without a tenant
     * @throws IllegalArgumentException when the SLA has a fraction of a second (the schema's ISO-8601
     *                                  duration has whole seconds)
     */
    UUID raise(RaisedException exception);

    /**
     * Publishes exception.Resolved for an exception this service raised for the current MFI.
     *
     * @param resolution how it was resolved, or {@code null}
     * @param resolvedBy user id, or {@code null} for an automatic resolution
     * @throws IllegalArgumentException when this service raised no such exception for the current MFI
     * @throws IllegalStateException    when it is already resolved, or without an active transaction
     */
    void resolve(UUID exceptionId, String resolution, UUID resolvedBy);

    /**
     * The publisher writing through the service's {@code outbox} and {@link ExceptionTables#RAISED_EXCEPTION}
     * on {@code dataSource}, the service's tenant-scoped {@code DataSource} (the outbox publisher's too).
     *
     * @param sourceService the raising package name, for example {@code payment-tracker}
     * @param clock         where the exception_id's time comes from (SIM-007)
     */
    static ExceptionPublisher outbox(DataSource dataSource, OutboxPublisher outbox, String sourceService,
            SmssClock clock) {
        return new JdbcExceptionPublisher(dataSource, outbox, sourceService, clock);
    }

    /** Placeholder used before smss-chassis#10 shipped: every call throws NotYetImplementedException. */
    static ExceptionPublisher unimplemented() {
        return Unimplemented.of(ExceptionPublisher.class, "exception events", "smss-chassis#10");
    }
}
