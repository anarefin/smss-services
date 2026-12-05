package com.smss.chassis.idempotency;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.internal.MaintenanceSql;
import com.smss.chassis.tenant.MaintenanceRole;
import java.time.Instant;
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
 * tenant in every placement of that DataSource (shared schema, each level-2 schema and level-3 database
 * its {@code TenantDirectory} lists), through the {@link MaintenanceRole} function
 * {@value MaintenanceRole#IDEMPOTENCY_PURGE}; no RLS policy opens rows to a tenantless session.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#06")
public final class IdempotencyRetentionJob {

    /** [Default] rows deleted per transaction; configurable. */
    public static final int DEFAULT_BATCH_SIZE = 1000;

    /** Spring property with the job's cron expression. */
    public static final String CRON_PROPERTY = "smss.idempotency.retention.cron";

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
        if (batchSize < 1 || batchSize > MaintenanceRole.MAX_ROWS_CEILING) {
            throw new IllegalArgumentException("batchSize must be between 1 and " + MaintenanceRole.MAX_ROWS_CEILING + ": " + batchSize);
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
        Instant cutoff = clock.now();
        return MaintenanceSql.purgeEveryPlacement(dataSource, MaintenanceRole.IDEMPOTENCY_PURGE, cutoff, batchSize);
    }
}
