package com.smss.chassis.testing;

import com.smss.chassis.workflow.SmssTemporal;
import io.temporal.client.WorkflowClient;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Temporal test kit (smss-chassis#16): the in-process Temporal test server with time skipping, wired like
 * production ({@link SmssTemporal} tenant interceptors, namespace {@value SmssTemporal#DEFAULT_NAMESPACE}).
 * A workflow that sleeps or waits on timers for days finishes in milliseconds; no Docker needed.
 *
 * <pre>{@code
 * try (TemporalTestKit kit = TemporalTestKit.start()) {
 *     Worker worker = kit.newWorker(TaskQueues.name("loan-servicing", "payout"));
 *     worker.registerWorkflowImplementationTypes(PayoutWorkflowImpl.class);
 *     worker.registerActivitiesImplementations(new PayoutActivitiesImpl(service));
 *     kit.startWorkers();
 *     TenantContext.runAs(mfiId, () -> kit.client().newWorkflowStub(PayoutWorkflow.class,
 *             WorkflowConventions.workflowOptions(queue, WorkflowIds.forCurrentTenant("payout", loanId))).run(cmd));
 * }
 * }</pre>
 *
 * <p>Consume as {@code testImplementation(testFixtures("com.smss:smss-chassis:<version>"))}; brings
 * {@code io.temporal:temporal-testing}.
 */
public final class TemporalTestKit implements AutoCloseable {

    private final TestWorkflowEnvironment environment;

    private TemporalTestKit(TestWorkflowEnvironment environment) {
        this.environment = environment;
    }

    /** A test environment starting at the current wall-clock time, with time skipping. */
    public static TemporalTestKit start() {
        return start(null);
    }

    /** A test environment starting at {@code initialTime} (null: now), with time skipping. */
    public static TemporalTestKit start(Instant initialTime) {
        TestEnvironmentOptions.Builder options = TestEnvironmentOptions.newBuilder()
                .setWorkflowClientOptions(SmssTemporal.clientOptions(SmssTemporal.DEFAULT_NAMESPACE))
                .setWorkerFactoryOptions(SmssTemporal.workerFactoryOptions())
                .setUseTimeskipping(true);
        if (initialTime != null) {
            options.setInitialTime(initialTime);
        }
        return new TemporalTestKit(TestWorkflowEnvironment.newInstance(options.build()));
    }

    /** A worker polling {@code taskQueue}; register implementations, then {@link #startWorkers()}. */
    public Worker newWorker(String taskQueue) {
        return environment.newWorker(Objects.requireNonNull(taskQueue, "taskQueue"));
    }

    /** Starts every worker created so far. */
    public void startWorkers() {
        environment.start();
    }

    /** The client, with the chassis tenant interceptor (starts carry the caller's {@code TenantContext}). */
    public WorkflowClient client() {
        return environment.getWorkflowClient();
    }

    /** The test server's current time. */
    public Instant now() {
        return Instant.ofEpochMilli(environment.currentTimeMillis());
    }

    /** Moves test time forward by {@code duration}, firing due timers. */
    public void sleep(Duration duration) {
        environment.sleep(Objects.requireNonNull(duration, "duration"));
    }

    /** The underlying Temporal test environment, for anything not covered here. */
    public TestWorkflowEnvironment environment() {
        return environment;
    }

    @Override
    public void close() {
        environment.close();
    }
}
