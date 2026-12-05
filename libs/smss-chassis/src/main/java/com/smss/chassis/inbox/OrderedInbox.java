package com.smss.chassis.inbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.exceptions.ExceptionPublisher;
import com.smss.chassis.internal.JdbcOrderedInbox;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * The inbox with the §18.3 ordering rule (OI-17): a consumer processes each aggregate's events in
 * aggregate_seq order. An event ahead of a missing aggregate_seq is recorded in the inbox and held
 * ({@link InboxTables#PARKED}) instead of blocking: the call returns, so the relay goes on delivering,
 * and other aggregates are processed meanwhile. When the missing event arrives, it and the held events
 * that follow it are processed in order in its transaction. A held event still waiting after the
 * {@link GapPolicy#gapTimeout() gap timeout} (5 minutes [Default]) goes to the exception queue:
 * {@link #escalateExpiredGaps()} raises exception.Raised ({@link GapPolicy#GAP_EXCEPTION_TYPE}) once
 * for it; if the gap fills later, the event is processed and the exception resolved.
 *
 * <p>Use it only for aggregates whose every event the consumer receives: the producer numbers all
 * events of an aggregate, so a consumer subscribed to some event types only would see gaps that never
 * fill. Use {@link InboxGuard#handleOnce} there. The first event of an aggregate must be aggregate_seq 1.
 * Needs {@link InboxTables#migrationSql}, {@link InboxTables#orderingMigrationSql}, the outbox and
 * {@link com.smss.chassis.exceptions.ExceptionTables} in the consumer's schema.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#10")
public interface OrderedInbox {

    /** What {@link #handleInOrder} did with the event. */
    enum Delivery {
        /** The handler ran for it (and for any held events it unblocked). */
        PROCESSED,
        /** Recorded and held until the missing aggregate_seq arrives. */
        PARKED,
        /** Redelivery of an event already processed or held: nothing done. */
        DUPLICATE,
        /** A new event whose aggregate_seq was already processed: not processed, exception raised. */
        STALE
    }

    /**
     * Records the event in the inbox and, if it is the aggregate's next aggregate_seq, runs the handler
     * for it and for the held events that follow, in one transaction it starts and commits with the
     * tenant from the envelope's mfi_id. Returns only after the commit, so the caller may answer 2xx.
     * When a handler throws, everything rolls back and the exception propagates (the relay retries).
     *
     * @throws IllegalStateException when called inside an active transaction
     */
    Delivery handleInOrder(String consumer, EventEnvelope envelope, Consumer<EventEnvelope> handler);

    /**
     * Raises one exception.Raised ({@link GapPolicy#GAP_EXCEPTION_TYPE}) for every held event older than
     * the gap timeout that has none yet, of every MFI and consumer of the schema; returns how many. Run
     * it without a tenant (see {@link InboxGapEscalationJob}).
     *
     * @throws IllegalStateException when called with a tenant set
     */
    int escalateExpiredGaps();

    /**
     * The ordered inbox on the service's tenant-scoped {@code dataSource} in transactions of
     * {@code transactionManager} (over that same {@code DataSource}).
     *
     * @param clock      when an event was held and when its gap expires (SIM-007)
     * @param exceptions the service's exception publisher, on the same {@code DataSource}
     */
    static OrderedInbox jdbc(DataSource dataSource, PlatformTransactionManager transactionManager, SmssClock clock,
            ExceptionPublisher exceptions, GapPolicy policy) {
        return new JdbcOrderedInbox(dataSource, transactionManager, clock, exceptions, policy);
    }
}
