package com.smss.chassis.outbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.internal.MaintenanceSql;
import com.smss.chassis.tenant.MaintenanceRole;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Deletes the service's own outbox rows older than the retention, in batches (decision proposal G6,
 * NFR-ARC-004 mechanism). Only the owning service deletes its outbox rows: the job works on the
 * {@link OutboxTables#OUTBOX} of the service's own schemas, and cdc-relay never deletes.
 *
 * <p>Retention is by age only: the service cannot know whether cdc-relay has delivered a row (G6 says
 * delete only delivered rows, but delivery state lives in the relay). Configure the retention longer
 * than the relay's whole delivery and retry window, so no undelivered row is ever old enough to purge.
 *
 * <p>Register it as a bean with the service's tenant-scoped {@code DataSource}; with
 * {@code @EnableScheduling} it runs on {@value #CRON_PROPERTY} (default hourly). It runs without a
 * tenant in every placement of that DataSource (shared schema, each level-2 schema and level-3 database
 * its {@code TenantDirectory} lists), through the {@link MaintenanceRole} function
 * {@value MaintenanceRole#OUTBOX_PURGE}; no RLS policy opens rows to a tenantless session.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0")
public final class OutboxRetentionJob {

    /** [Default] retention (decision proposal G6); configurable. */
    public static final Duration DEFAULT_RETENTION = Duration.ofDays(7);

    /** [Default] rows deleted per transaction; configurable. */
    public static final int DEFAULT_BATCH_SIZE = 1000;

    /** Spring property with the job's cron expression. */
    public static final String CRON_PROPERTY = "smss.outbox.retention.cron";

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
        if (batchSize < 1 || batchSize > MaintenanceRole.MAX_ROWS_CEILING) {
            throw new IllegalArgumentException("batchSize must be between 1 and " + MaintenanceRole.MAX_ROWS_CEILING + ": " + batchSize);
        }
        this.batchSize = batchSize;
    }

    /** Scheduled entry point; see {@link #purge()}. */
    @Scheduled(cron = "${" + CRON_PROPERTY + ":0 17 * * * *}")
    public void run() {
        purge();
    }

    /**
     * Deletes every outbox row that occurred before {@code clock.now() - retention} in every placement,
     * one batch per transaction, and returns how many it deleted.
     *
     * @throws IllegalStateException when called with a tenant set: the job spans all MFIs of the schema
     */
    public long purge() {
        if (TenantContext.current().isPresent()) {
            throw new IllegalStateException("The outbox retention job runs without a tenant");
        }
        Instant cutoff = clock.now().minus(retention);
        return MaintenanceSql.purgeEveryPlacement(dataSource, MaintenanceRole.OUTBOX_PURGE, cutoff, batchSize);
    }
}
