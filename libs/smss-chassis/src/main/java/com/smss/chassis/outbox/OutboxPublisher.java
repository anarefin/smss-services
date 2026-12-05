package com.smss.chassis.outbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.internal.JdbcOutboxPublisher;
import com.smss.chassis.internal.Unimplemented;
import java.util.function.Supplier;
import javax.sql.DataSource;
import tools.jackson.databind.ObjectMapper;

/**
 * Writes an outbox row in the caller's transaction (D-30): call it from the same
 * {@code @Transactional} service method that saves the entity. Debezium CDC (cdc-relay) publishes
 * the row. Publishing outside an active transaction is refused.
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public interface OutboxPublisher {

    /**
     * Writes the outbox row and returns the full envelope it stored: a new time-ordered (v7)
     * {@code event_id}, {@code mfi_id} from the tenant context, the next {@code aggregate_seq} of the
     * aggregate (1 for its first event, then +1 per event, no gaps), {@code occurred_at} from the
     * chassis clock.
     *
     * @throws IllegalStateException without an active Spring transaction on the publisher's
     *                               {@code DataSource}
     * @throws com.smss.chassis.tenant.MissingTenantException without a tenant
     * @throws IllegalArgumentException when the payload is not a JSON object, the message sets its
     *                               own {@code aggregateSeq}, or an envelope field is invalid
     */
    EventEnvelope publish(OutboxMessage message);

    /**
     * The publisher writing to {@link OutboxTables#OUTBOX} through {@code dataSource}, the service's
     * tenant-scoped {@code DataSource} (the same instance its transaction manager uses, so the row
     * joins the caller's transaction; JPA and JDBC transactions both work).
     *
     * @param source        the producing package name, for example {@code loan-servicing}
     * @param clock         where {@code occurred_at} comes from (SIM-007)
     * @param json          the service's Jackson 3 mapper (with {@code SmssJsonModule}) for payloads
     * @param correlationId the current ptx or request id, may return {@code null}
     */
    static OutboxPublisher jdbc(DataSource dataSource, String source, SmssClock clock, ObjectMapper json,
            Supplier<String> correlationId) {
        return new JdbcOutboxPublisher(dataSource, source, clock, json, correlationId);
    }

    /** Placeholder used before smss-chassis#04 shipped: every call throws NotYetImplementedException. */
    static OutboxPublisher unimplemented() {
        return Unimplemented.of(OutboxPublisher.class, "outbox", "smss-chassis#04");
    }
}
