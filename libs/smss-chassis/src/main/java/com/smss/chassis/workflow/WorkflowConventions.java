package com.smss.chassis.workflow;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.tenant.MissingTenantException;
import io.temporal.activity.ActivityOptions;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.client.WorkflowOptions;
import io.temporal.common.RetryOptions;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Default retry policy and timeouts for SMSS workflows and activities (smss-chassis#16). Every value is a
 * [Default]: a workflow overrides any of them with the {@code Consumer} overloads and keeps the rest.
 *
 * <ul>
 *   <li>Activities: start-to-close {@link #DEFAULT_START_TO_CLOSE} (30 s), schedule-to-close
 *       {@link #DEFAULT_SCHEDULE_TO_CLOSE} (10 min, all attempts together), retry from
 *       {@link #DEFAULT_INITIAL_INTERVAL} (1 s) doubling ({@link #DEFAULT_BACKOFF_COEFFICIENT}) up to
 *       {@link #DEFAULT_MAXIMUM_INTERVAL} (1 min), at most {@link #DEFAULT_MAXIMUM_ATTEMPTS} (10) attempts;
 *       {@link #NON_RETRYABLE} errors (bad input, missing tenant) fail at once. Activities are retried,
 *       so they must be idempotent ({@link ActivityIdempotency}).</li>
 *   <li>Workflows: no execution or run timeout (maker-checker, onboarding and period close wait for
 *       people for days; use timers in the workflow instead), workflow task timeout
 *       {@link #DEFAULT_WORKFLOW_TASK_TIMEOUT} (10 s), ID reuse {@link #DEFAULT_ID_REUSE_POLICY}
 *       (a business key runs once; use ALLOW_DUPLICATE_FAILED_ONLY where a failed run may be restarted).
 *       A start for an ID that is running is refused by the server and answered with the existing run by
 *       {@link WorkflowStarter#startOnce}.</li>
 * </ul>
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#16")
public final class WorkflowConventions {

    /** [Default] activity start-to-close timeout: one attempt. */
    public static final Duration DEFAULT_START_TO_CLOSE = Duration.ofSeconds(30);

    /** [Default] activity schedule-to-close timeout: every attempt together. */
    public static final Duration DEFAULT_SCHEDULE_TO_CLOSE = Duration.ofMinutes(10);

    /** [Default] first retry delay. */
    public static final Duration DEFAULT_INITIAL_INTERVAL = Duration.ofSeconds(1);

    /** [Default] retry delay growth per attempt (Temporal takes a double here; not a money value). */
    public static final double DEFAULT_BACKOFF_COEFFICIENT = 2.0;

    /** [Default] longest retry delay. */
    public static final Duration DEFAULT_MAXIMUM_INTERVAL = Duration.ofMinutes(1);

    /** [Default] most attempts of one activity (first attempt included). */
    public static final int DEFAULT_MAXIMUM_ATTEMPTS = 10;

    /** [Default] workflow task timeout. */
    public static final Duration DEFAULT_WORKFLOW_TASK_TIMEOUT = Duration.ofSeconds(10);

    /** [Default] workflow ID reuse policy: a business key runs once. */
    public static final WorkflowIdReusePolicy DEFAULT_ID_REUSE_POLICY =
            WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE;

    /** Error types never retried: retrying cannot fix them. */
    public static final List<String> NON_RETRYABLE = List.of(
            IllegalArgumentException.class.getName(), MissingTenantException.class.getName());

    private WorkflowConventions() {
    }

    /** The default activity retry policy. */
    public static RetryOptions retryOptions() {
        return RetryOptions.newBuilder()
                .setInitialInterval(DEFAULT_INITIAL_INTERVAL)
                .setBackoffCoefficient(DEFAULT_BACKOFF_COEFFICIENT)
                .setMaximumInterval(DEFAULT_MAXIMUM_INTERVAL)
                .setMaximumAttempts(DEFAULT_MAXIMUM_ATTEMPTS)
                .setDoNotRetry(NON_RETRYABLE.toArray(String[]::new))
                .build();
    }

    /** The default activity options (timeouts and {@link #retryOptions()}). */
    public static ActivityOptions activityOptions() {
        return activityOptions(b -> { });
    }

    /** The default activity options with {@code overrides} applied on top. */
    public static ActivityOptions activityOptions(Consumer<ActivityOptions.Builder> overrides) {
        Objects.requireNonNull(overrides, "overrides");
        ActivityOptions.Builder b = ActivityOptions.newBuilder()
                .setStartToCloseTimeout(DEFAULT_START_TO_CLOSE)
                .setScheduleToCloseTimeout(DEFAULT_SCHEDULE_TO_CLOSE)
                .setRetryOptions(retryOptions());
        overrides.accept(b);
        return b.build();
    }

    /** The default options to start workflow {@code workflowId} (see {@link WorkflowIds}) on {@code taskQueue}. */
    public static WorkflowOptions workflowOptions(String taskQueue, String workflowId) {
        return workflowOptions(taskQueue, workflowId, b -> { });
    }

    /** The default workflow options with {@code overrides} applied on top. */
    public static WorkflowOptions workflowOptions(String taskQueue, String workflowId,
            Consumer<WorkflowOptions.Builder> overrides) {
        Objects.requireNonNull(taskQueue, "taskQueue");
        Objects.requireNonNull(workflowId, "workflowId");
        Objects.requireNonNull(overrides, "overrides");
        WorkflowOptions.Builder b = WorkflowOptions.newBuilder()
                .setTaskQueue(taskQueue)
                .setWorkflowId(workflowId)
                .setWorkflowTaskTimeout(DEFAULT_WORKFLOW_TASK_TIMEOUT)
                .setWorkflowIdReusePolicy(DEFAULT_ID_REUSE_POLICY);
        overrides.accept(b);
        return b.build();
    }
}
