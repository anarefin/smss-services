package com.smss.chassis.outbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.tenant.TenantContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Deletes the service's own outbox rows older than the retention, in batches (decision proposal G6,
 * NFR-ARC-004 mechanism). Only the owning service deletes its outbox rows: the job works on the
 * unqualified {@link OutboxTables#OUTBOX} of the service role's own schema, and cdc-relay never
 * deletes. Keep the retention longer than the relay's delivery and retry window.
 *
 * <p>Register it as a bean with the service's tenant-scoped {@code DataSource}; with
 * {@code @EnableScheduling} it runs on {@value #CRON_PROPERTY} (default hourly). It runs without a
 * tenant: the outbox's retention policies (see {@link OutboxTables}) open only rows older than the
 * cutoff, and only for the job's own transaction.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0")
public final class OutboxRetentionJob {

    /** [Default] retention (decision proposal G6); configurable. */
    public static final Duration DEFAULT_RETENTION = Duration.ofDays(7);

    /** [Default] rows deleted per transaction; configurable. */
    public static final int DEFAULT_BATCH_SIZE = 1000;

    /** Spring property with the job's cron expression. */
    public static final String CRON_PROPERTY = "smss.outbox.retention.cron";

    private static final String DELETE_BATCH = "DELETE FROM " + OutboxTables.OUTBOX + " WHERE id IN (SELECT id FROM "
            + OutboxTables.OUTBOX + " WHERE occurred_at < CAST(? AS timestamptz) ORDER BY occurred_at LIMIT ?)";

    private final DataSource dataSource;
    private final SmssClock clock;
    private final Duration retention;
    private final int batchSize;

    /** A job with the [Default] retention and batch size. */
    public OutboxRetentionJob(DataSource dataSource, SmssClock clock) {
        this(dataSource, clock, DEFAULT_RETENTION, DEFAULT_BATCH_SIZE);
    }

    public OutboxRetentionJob(DataSource dataSource, SmssClock clock, Duration retention, int batchSize) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.retention = Objects.requireNonNull(retention, "retention");
        if (retention.isNegative() || retention.isZero()) {
            throw new IllegalArgumentException("retention must be positive: " + retention);
        }
        if (batchSize < 1) {
            throw new IllegalArgumentException("batchSize must be >= 1: " + batchSize);
        }
        this.batchSize = batchSize;
    }

    /** Scheduled entry point; see {@link #purge()}. */
    @Scheduled(cron = "${" + CRON_PROPERTY + ":0 17 * * * *}")
    public void run() {
        purge();
    }

    /**
     * Deletes every outbox row that occurred before {@code clock.now() - retention}, one batch per
     * transaction, and returns how many it deleted.
     *
     * @throws IllegalStateException when called with a tenant set: the job spans all MFIs of the schema
     */
    public long purge() {
        if (TenantContext.current().isPresent()) {
            throw new IllegalStateException("The outbox retention job runs without a tenant");
        }
        String cutoff = clock.now().minus(retention).toString();
        long total = 0;
        int deleted;
        do {
            deleted = deleteBatch(cutoff);
            total += deleted;
        } while (deleted == batchSize);
        return total;
    }

    private int deleteBatch(String cutoff) {
        try (Connection c = dataSource.getConnection()) {
            boolean autoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                try (PreparedStatement set = c.prepareStatement("SELECT set_config(?, ?, true)")) {
                    set.setString(1, OutboxTables.PURGE_BEFORE_SETTING);
                    set.setString(2, cutoff);
                    set.execute();
                }
                int n;
                try (PreparedStatement delete = c.prepareStatement(DELETE_BATCH)) {
                    delete.setString(1, cutoff);
                    delete.setInt(2, batchSize);
                    n = delete.executeUpdate();
                }
                c.commit();
                return n;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("outbox retention batch failed: " + e.getMessage(), e);
        }
    }
}
