package com.smss.chassis.internal;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.inbox.InboxGuard;
import com.smss.chassis.inbox.InboxTables;
import com.smss.chassis.tenant.TenantContext;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Not public API. {@link InboxGuard#jdbc}: inbox row and handler in one transaction it commits. */
public final class JdbcInboxGuard implements InboxGuard {

    // The primary key makes a concurrent duplicate wait for the first delivery's commit, then do nothing.
    private static final String INSERT = "INSERT INTO " + InboxTables.INBOX
            + " (mfi_id, consumer, event_id, processed_at) VALUES (?, ?, ?, ?)"
            + " ON CONFLICT (mfi_id, consumer, event_id) DO NOTHING";

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final SmssClock clock;

    public JdbcInboxGuard(DataSource dataSource, PlatformTransactionManager transactionManager, SmssClock clock) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.tx = new TransactionTemplate(Objects.requireNonNull(transactionManager, "transactionManager"));
        this.clock = Objects.requireNonNull(clock, "clock");
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public boolean handleOnce(String consumer, EventEnvelope envelope, Consumer<EventEnvelope> handler) {
        Objects.requireNonNull(consumer, "consumer");
        Objects.requireNonNull(envelope, "envelope");
        Objects.requireNonNull(handler, "handler");
        if (consumer.isBlank()) {
            throw new IllegalArgumentException("consumer must not be blank");
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("handleOnce starts and commits its own transaction so that the 2xx "
                    + "answer follows the inbox commit (D-30): do not call it inside a transaction");
        }
        return TenantContext.callAs(envelope.mfiId(), () -> Boolean.TRUE.equals(tx.execute(status -> {
            if (!TransactionSynchronizationManager.hasResource(dataSource)) {
                throw new IllegalStateException("The inbox transaction manager must manage the inbox DataSource "
                        + "(the service's tenant-scoped DataSource)");
            }
            OffsetDateTime processedAt = OffsetDateTime.ofInstant(clock.now().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
            if (jdbc.update(INSERT, envelope.mfiId(), consumer, envelope.eventId(), processedAt) == 0) {
                return false;
            }
            handler.accept(envelope);
            return true;
        })));
    }

    @Override
    public String toString() {
        return "JdbcInboxGuard";
    }
}
