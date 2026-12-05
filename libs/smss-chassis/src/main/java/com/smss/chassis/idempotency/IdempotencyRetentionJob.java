package com.smss.chassis.idempotency;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.tenant.TenantContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Deletes expired Idempotency-Key rows of every MFI in the service's own schema, in batches, so the
 * table holds about one retention period (§18.1, 7 days [Default]). Expired keys are already ignored
 * by {@link IdempotencyStore}; this job only reclaims space.
 *
 * <p>Register it as a bean with the service's tenant-scoped {@code DataSource}; with
 * {@code @EnableScheduling} it runs on {@value #CRON_PROPERTY} (default hourly). It runs without a
 * tenant: the retention policies of {@link IdempotencyTables} open only rows expired before now.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#06")
public final class IdempotencyRetentionJob {

    /** [Default] rows deleted per transaction; configurable. */
    public static final int DEFAULT_BATCH_SIZE = 1000;

    /** Spring property with the job's cron expression. */
    public static final String CRON_PROPERTY = "smss.idempotency.retention.cron";

    private static final String T = IdempotencyTables.IDEMPOTENCY_KEY;
    private static final String DELETE_BATCH = "DELETE FROM " + T + " WHERE (mfi_id, idempotency_key) IN"
            + " (SELECT mfi_id, idempotency_key FROM " + T + " WHERE expires_at <= CAST(? AS timestamptz)"
            + " ORDER BY expires_at LIMIT ?)";

    private final DataSource dataSource;
    private final SmssClock clock;
    private final int batchSize;

    /** A job with the [Default] batch size. */
    public IdempotencyRetentionJob(DataSource dataSource, SmssClock clock) {
        this(dataSource, clock, DEFAULT_BATCH_SIZE);
    }

    public IdempotencyRetentionJob(DataSource dataSource, SmssClock clock, int batchSize) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (batchSize < 1) {
            throw new IllegalArgumentException("batchSize must be >= 1: " + batchSize);
        }
        this.batchSize = batchSize;
    }

    /** Scheduled entry point; see {@link #purge()}. */
    @Scheduled(cron = "${" + CRON_PROPERTY + ":0 23 * * * *}")
    public void run() {
        purge();
    }

    /**
     * Deletes every key that expired at or before {@code clock.now()}, one batch per transaction, and
     * returns how many it deleted.
     *
     * @throws IllegalStateException when called with a tenant set: the job spans all MFIs of the schema
     */
    public long purge() {
        if (TenantContext.current().isPresent()) {
            throw new IllegalStateException("The idempotency retention job runs without a tenant");
        }
        String cutoff = clock.now().toString();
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
                    set.setString(1, IdempotencyTables.PURGE_BEFORE_SETTING);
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
            throw new IllegalStateException("idempotency retention batch failed: " + e.getMessage(), e);
        }
    }
}
