package com.smss.chassis.inbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.internal.JdbcInboxGuard;
import com.smss.chassis.internal.Unimplemented;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Inbox de-duplication for a service's {@code POST /events} controller (§17.1, D-30): records
 * (consumer, event_id, processed_at) and runs the handler in one transaction, with the tenant set from
 * the envelope's mfi_id. A redelivered event_id is a no-op. {@link EventsEndpoint} wraps it for the
 * controller (relay check, envelope validation, 2xx).
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public interface InboxGuard {

    /**
     * Runs {@code handler} once per (consumer, event_id). Starts and commits its own transaction with
     * {@link com.smss.chassis.tenant.TenantContext} set to the envelope's mfi_id: the inbox row is
     * inserted first, then the handler runs in the same transaction (its {@code @Transactional}
     * service methods join it). Returns only after the commit, so the caller may answer 2xx. When the
     * handler throws, the transaction (inbox row included) rolls back and the exception propagates.
     *
     * @return {@code true} if the handler ran, {@code false} if the event was a redelivery
     * @throws IllegalStateException when called inside an active transaction (the commit would come
     *                               after the 2xx), or when the transaction manager does not manage
     *                               this guard's {@code DataSource}
     */
    boolean handleOnce(String consumer, EventEnvelope envelope, Consumer<EventEnvelope> handler);

    /**
     * The guard writing to {@link InboxTables#INBOX} through {@code dataSource}, the service's
     * tenant-scoped {@code DataSource}, in transactions of {@code transactionManager} (the service's
     * JPA or JDBC transaction manager over that same {@code DataSource}).
     *
     * @param clock where {@code processed_at} comes from (SIM-007)
     */
    static InboxGuard jdbc(DataSource dataSource, PlatformTransactionManager transactionManager, SmssClock clock) {
        return new JdbcInboxGuard(dataSource, transactionManager, clock);
    }

    /** Placeholder used before smss-chassis#05 shipped: every call throws NotYetImplementedException. */
    static InboxGuard unimplemented() {
        return Unimplemented.of(InboxGuard.class, "inbox", "smss-chassis#05");
    }
}
