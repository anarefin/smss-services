package com.smss.chassis.workflow;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.internal.JdbcActivityIdempotency;
import io.temporal.activity.Activity;
import io.temporal.activity.ActivityInfo;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;

/**
 * Idempotent activities (smss-chassis#16, D-30): every activity carries an Idempotency-Key that stays the
 * same across its retries ({@link #currentKey()}), and {@link #runOnce} makes the activity's entity and
 * outbox writes happen once per key. The key is recorded in the service's
 * {@link com.smss.chassis.idempotency.IdempotencyTables#IDEMPOTENCY_KEY} table in the caller's
 * transaction, together with the entity and the outbox row: either all of them commit or none, so an
 * attempt retried after a crash finds the key and writes nothing. Pass the same key as the
 * {@code Idempotency-Key} header when the activity calls another service.
 *
 * <pre>{@code
 * @Transactional
 * public void disburse(UUID key, DisburseCommand cmd) {       // @Service, called by the activity
 *     activityIdempotency.runOnce(key, () -> {
 *         repository.save(entity);
 *         outboxPublisher.publish(message);
 *     });
 * }
 * // in the activity implementation: service.disburse(ActivityIdempotency.currentKey(), cmd);
 * }</pre>
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#16")
public interface ActivityIdempotency {

    /** Request hash recorded with an activity's key (an HTTP request with the same key is a conflict). */
    String REQUEST_HASH = "temporal-activity";

    /** [Default] how long a key is kept; longer than any activity's schedule-to-close timeout. */
    Duration DEFAULT_RETENTION = Duration.ofDays(7);

    /**
     * Runs {@code work} in the caller's transaction unless a committed attempt already used {@code key}
     * for the current tenant. Returns {@code true} when {@code work} ran, {@code false} when it was
     * skipped. A concurrent attempt with the same key waits for the first to commit or roll back.
     *
     * @throws IllegalStateException outside an active Spring transaction on the store's {@code DataSource}
     * @throws com.smss.chassis.tenant.MissingTenantException without a tenant
     * @throws com.smss.chassis.problem.ApiProblemException IDEMPOTENCY_CONFLICT when an HTTP request
     *         holds the key
     */
    boolean runOnce(UUID key, Runnable work);

    /**
     * The current activity's Idempotency-Key: the same for every attempt of one scheduled activity, and
     * different for every other activity (see {@link #keyOf}).
     *
     * @throws IllegalStateException outside an activity
     */
    static UUID currentKey() {
        ActivityInfo info;
        try {
            info = Activity.getExecutionContext().getInfo();
        } catch (RuntimeException e) {
            throw new IllegalStateException("ActivityIdempotency.currentKey() is only available inside an activity", e);
        }
        return keyOf(info.getNamespace(), info.getWorkflowId(), info.getWorkflowRunId(), info.getActivityId());
    }

    /** Name-based (v3) UUID of namespace, workflow ID, run ID and activity ID. */
    static UUID keyOf(String namespace, String workflowId, String runId, String activityId) {
        String name = "smss-activity\n" + Objects.requireNonNull(namespace, "namespace") + "\n"
                + Objects.requireNonNull(workflowId, "workflowId") + "\n" + Objects.requireNonNull(runId, "runId")
                + "\n" + Objects.requireNonNull(activityId, "activityId");
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    /** On the service's tenant-scoped {@code DataSource}, keys kept {@link #DEFAULT_RETENTION}. */
    static ActivityIdempotency jdbc(DataSource dataSource, SmssClock clock) {
        return jdbc(dataSource, clock, DEFAULT_RETENTION);
    }

    /** As {@link #jdbc(DataSource, SmssClock)} with a configured, positive {@code retention}. */
    static ActivityIdempotency jdbc(DataSource dataSource, SmssClock clock, Duration retention) {
        return new JdbcActivityIdempotency(dataSource, clock, retention);
    }
}
