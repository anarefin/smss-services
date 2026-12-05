package com.smss.chassis.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.outbox.OutboxMessage;
import com.smss.chassis.outbox.OutboxPublisher;
import com.smss.chassis.outbox.OutboxTables;
import com.smss.chassis.idempotency.IdempotencyTables;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.tenant.MissingTenantException;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.tenant.TenantDataSource;
import com.smss.chassis.testing.RlsTestHarness;
import com.smss.chassis.testing.TemporalTestKit;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import io.temporal.activity.ActivityOptions;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.common.RetryOptions;
import io.temporal.worker.Worker;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * smss-chassis#16 (D-24, D-32 d): Temporal workers with tenant context from workflow to activities,
 * deterministic workflow IDs, activities idempotent on their Idempotency-Key, documented conventions and
 * the time-skipping test kit. Runs on the in-process Temporal test server and real PostgreSQL with RLS.
 */
public class TemporalWorkflowTest {

    private static final String SCHEMA = "workflow_svc";
    private static final String QUEUE = TaskQueues.name("loan-servicing", "payout");
    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-0000000016aa");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-0000000016bb");
    // Early on purpose: UUID v7 event ids are monotonic per JVM, so a later fixed time would skew other tests.
    private static final Instant NOW = Instant.parse("2026-01-02T08:00:00Z");

    private static DataSource ds;
    private static JdbcTemplate jdbc;
    private static TransactionTemplate tx;
    private static TemporalTestKit kit;

    // ---- workflows and activities a service would keep in its .workflow package ----

    @WorkflowInterface
    public interface ProbeWorkflow {
        @WorkflowMethod
        List<String> run(int activities);
    }

    @ActivityInterface
    public interface ProbeActivities {
        /** "tenant|rows visible": the activity's tenant and what it can read through RLS. */
        @ActivityMethod
        String probe();
    }

    public static class ProbeWorkflowImpl implements ProbeWorkflow {
        private final ProbeActivities activities =
                Workflow.newActivityStub(ProbeActivities.class, WorkflowConventions.activityOptions());

        @Override
        public List<String> run(int n) {
            List<String> seen = new ArrayList<>();
            seen.add("workflow|" + TenantContext.current().map(UUID::toString).orElse("none"));
            for (int i = 0; i < n; i++) {
                seen.add(activities.probe());
            }
            return seen;
        }
    }

    public static class ProbeActivitiesImpl implements ProbeActivities {
        @Override
        public String probe() {
            long rows = jdbc.queryForObject("SELECT count(*) FROM payout", Long.class);
            return TenantContext.current().map(UUID::toString).orElse("none") + "|" + rows;
        }
    }

    @WorkflowInterface
    public interface ApprovalWorkflow {
        @WorkflowMethod
        String run(String businessKey);

        @SignalMethod
        void decide(String decision);
    }

    public static class ApprovalWorkflowImpl implements ApprovalWorkflow {
        private String decision;

        @Override
        public String run(String businessKey) {
            Workflow.await(() -> decision != null);
            return businessKey + ":" + decision;
        }

        @Override
        public void decide(String decision) {
            this.decision = decision;
        }
    }

    @WorkflowInterface
    public interface DisburseWorkflow {
        @WorkflowMethod
        void run(String loanId);
    }

    @ActivityInterface
    public interface DisburseActivities {
        @ActivityMethod
        void disburse(String loanId);
    }

    public static class DisburseWorkflowImpl implements DisburseWorkflow {
        // A per-workflow override of the conventions: faster retries, everything else default.
        private final DisburseActivities activities = Workflow.newActivityStub(DisburseActivities.class,
                WorkflowConventions.activityOptions(b -> b.setRetryOptions(
                        RetryOptions.newBuilder(WorkflowConventions.retryOptions())
                                .setInitialInterval(Duration.ofMillis(10)).build())));

        @Override
        public void run(String loanId) {
            activities.disburse(loanId);
        }
    }

    /** Saves the entity and its outbox row once per Idempotency-Key, then "crashes" on the first attempts. */
    public static class DisburseActivitiesImpl implements DisburseActivities {
        static final Map<String, AtomicInteger> ATTEMPTS = new ConcurrentHashMap<>();
        static final List<UUID> KEYS = new CopyOnWriteArrayList<>();
        static final List<Boolean> RAN = new CopyOnWriteArrayList<>();
        static volatile int crashesAfterCommit;
        static volatile int failuresBeforeCommit;

        private final ActivityIdempotency idempotency = ActivityIdempotency.jdbc(ds, SmssClock.fixed(NOW, SmssClock.EAT));
        private final OutboxPublisher outbox =
                OutboxPublisher.jdbc(ds, "loan-servicing", SmssClock.fixed(NOW, SmssClock.EAT), new ObjectMapper(), () -> "wf");

        @Override
        public void disburse(String loanId) {
            int attempt = ATTEMPTS.computeIfAbsent(loanId, k -> new AtomicInteger()).incrementAndGet();
            UUID key = ActivityIdempotency.currentKey();
            KEYS.add(key);
            boolean ran = Boolean.TRUE.equals(tx.execute(s -> idempotency.runOnce(key, () -> {
                jdbc.update("INSERT INTO disbursement (id, mfi_id, loan_id) VALUES (gen_random_uuid(), ?, ?)",
                        TenantContext.require(), loanId);
                outbox.publish(new OutboxMessage("loan.Disbursed", 1, "loan", loanId, LocalDate.parse("2026-12-05"),
                        Map.of("loan_id", loanId)));
                if (attempt <= failuresBeforeCommit) {
                    throw new IllegalStateException("database went away before commit");
                }
            })));
            RAN.add(ran);
            if (attempt <= crashesAfterCommit) {
                // The worker dies after the commit and before Temporal hears the result: Temporal retries.
                throw new IllegalStateException("worker crashed after commit");
            }
        }
    }

    @WorkflowInterface
    public interface ReminderWorkflow {
        @WorkflowMethod
        String run();
    }

    public static class ReminderWorkflowImpl implements ReminderWorkflow {
        @Override
        public String run() {
            Workflow.sleep(Duration.ofDays(30));
            return "reminded at " + Instant.ofEpochMilli(Workflow.currentTimeMillis());
        }
    }

    @BeforeAll
    static void setUp() {
        RlsTestHarness pg = RlsTestHarness.shared();
        String role = pg.createServiceSchema(SCHEMA);
        pg.execute(role, "CREATE TABLE payout (id uuid PRIMARY KEY);"
                + TenantDataSource.rlsMigrationSql(SCHEMA, "payout")
                + "CREATE TABLE disbursement (id uuid PRIMARY KEY, loan_id text NOT NULL);"
                + TenantDataSource.rlsMigrationSql(SCHEMA, "disbursement")
                + OutboxTables.migrationSql(SCHEMA)
                + IdempotencyTables.migrationSql(SCHEMA));
        ds = TenantDataSource.wrap(pg.serviceDataSource(role));
        jdbc = new JdbcTemplate(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        for (int i = 0; i < 2; i++) {
            TenantContext.runAs(MFI_A, () -> jdbc.update("INSERT INTO payout (id, mfi_id) VALUES (gen_random_uuid(), ?)", MFI_A));
        }
        for (int i = 0; i < 3; i++) {
            TenantContext.runAs(MFI_B, () -> jdbc.update("INSERT INTO payout (id, mfi_id) VALUES (gen_random_uuid(), ?)", MFI_B));
        }

        kit = TemporalTestKit.start(NOW);
        Worker worker = kit.newWorker(QUEUE);
        worker.registerWorkflowImplementationTypes(ProbeWorkflowImpl.class, ApprovalWorkflowImpl.class,
                DisburseWorkflowImpl.class, ReminderWorkflowImpl.class);
        worker.registerActivitiesImplementations(new ProbeActivitiesImpl(), new DisburseActivitiesImpl());
        kit.startWorkers();
    }

    @AfterAll
    static void tearDown() {
        kit.close();
    }

    private static List<String> probe(int activities) {
        ProbeWorkflow wf = kit.client().newWorkflowStub(ProbeWorkflow.class,
                WorkflowConventions.workflowOptions(QUEUE, "probe-" + UUID.randomUUID()));
        return wf.run(activities);
    }

    private static boolean claim(ActivityIdempotency idempotency, UUID key) {
        return Boolean.TRUE.equals(tx.execute(s -> idempotency.runOnce(key, () -> { })));
    }

    private static long countAs(UUID mfiId, String sql, Object... args) {
        return TenantContext.callAs(mfiId, () -> jdbc.queryForObject(sql, Long.class, args));
    }

    // ---- AC 1: tenant context from workflow to activities ----

    @Test
    void CH16_workflowStartedForMfiARunsEveryActivityWithTenantA() {
        List<String> seen = TenantContext.callAs(MFI_A, () -> probe(3));
        assertEquals(List.of("workflow|" + MFI_A, MFI_A + "|2", MFI_A + "|2", MFI_A + "|2"), seen);

        List<String> seenB = TenantContext.callAs(MFI_B, () -> probe(2));
        assertEquals(List.of("workflow|" + MFI_B, MFI_B + "|3", MFI_B + "|3"), seenB);
    }

    @Test
    void CH16_activityWithoutTenantContextReadsZeroRows() {
        // Run tenant workflows first so the worker's (reused) threads have carried a tenant before.
        TenantContext.runAs(MFI_A, () -> probe(3));
        TenantContext.runAs(MFI_B, () -> probe(3));

        List<String> seen = probe(4);
        assertEquals(List.of("workflow|none", "none|0", "none|0", "none|0", "none|0"), seen);
        assertTrue(TenantContext.current().isEmpty());
    }

    // ---- AC 2: deterministic workflow IDs ----

    @Test
    void CH16_workflowIdIsDeterministicFromTypeTenantAndBusinessKey() {
        String id = WorkflowIds.of("payout", MFI_A, "LN-2026-0001");
        assertEquals("payout:" + MFI_A + ":LN-2026-0001", id);
        assertEquals(id, WorkflowIds.of("payout", MFI_A, "LN-2026-0001"));
        assertNotEquals(id, WorkflowIds.of("payout", MFI_B, "LN-2026-0001"), "same key, other MFI: other workflow");
        assertNotEquals(id, WorkflowIds.of("period-close", MFI_A, "LN-2026-0001"));
        assertEquals(id, TenantContext.callAs(MFI_A, () -> WorkflowIds.forCurrentTenant("payout", "LN-2026-0001")));
        assertEquals(MFI_A, WorkflowIds.mfiOf(id).orElseThrow());
        assertTrue(WorkflowIds.mfiOf("random-id").isEmpty());

        assertThrows(MissingTenantException.class, () -> WorkflowIds.forCurrentTenant("payout", "LN-1"));
        assertThrows(IllegalArgumentException.class, () -> WorkflowIds.of("Payout", MFI_A, "LN-1"));
        assertThrows(IllegalArgumentException.class, () -> WorkflowIds.of("payout", MFI_A, ""));
        assertThrows(IllegalArgumentException.class, () -> WorkflowIds.of("payout", MFI_A, "LN 1"));
        assertThrows(IllegalArgumentException.class, () -> WorkflowIds.of("payout", MFI_A, "x".repeat(201)));
        assertThrows(NullPointerException.class, () -> WorkflowIds.of("payout", null, "LN-1"));
    }

    @Test
    void CH16_startingTheSameBusinessKeyTwiceYieldsOneWorkflowAndReturnsTheExistingRun() {
        WorkflowClient client = kit.client();
        String key = "TASK-" + UUID.randomUUID();
        String id = WorkflowIds.of("maker-checker", MFI_A, key);
        WorkflowOptions options = WorkflowConventions.workflowOptions(QUEUE, id);

        StartedWorkflow first = TenantContext.callAs(MFI_A, () -> WorkflowStarter.startOnce(client, ApprovalWorkflow.class,
                options, wf -> WorkflowClient.start(wf::run, key)));
        StartedWorkflow second = TenantContext.callAs(MFI_A, () -> WorkflowStarter.startOnce(client, ApprovalWorkflow.class,
                options, wf -> WorkflowClient.start(wf::run, key)));

        assertTrue(first.started());
        assertFalse(second.started());
        assertEquals(id, first.workflowId());
        assertEquals(first.workflowId(), second.workflowId());
        assertEquals(first.runId(), second.runId(), "the second start returns the existing run");

        client.newWorkflowStub(ApprovalWorkflow.class, id).decide("APPROVED");
        assertEquals(key + ":APPROVED", WorkflowStub.fromTyped(client.newWorkflowStub(ApprovalWorkflow.class, id))
                .getResult(String.class));

        // Completed: the business key still runs once (REJECT_DUPLICATE default) and the same run comes back.
        StartedWorkflow third = TenantContext.callAs(MFI_A, () -> WorkflowStarter.startOnce(client, ApprovalWorkflow.class,
                options, wf -> WorkflowClient.start(wf::run, key)));
        assertFalse(third.started());
        assertEquals(first.runId(), third.runId());
    }

    @Test
    void CH16_startOnceNeedsTheCurrentTenantsDeterministicId() {
        WorkflowClient client = kit.client();
        WorkflowOptions ofB = WorkflowConventions.workflowOptions(QUEUE, WorkflowIds.of("maker-checker", MFI_B, "T-1"));
        WorkflowOptions randomId = WorkflowConventions.workflowOptions(QUEUE, "maker-checker-" + UUID.randomUUID());

        assertThrows(MissingTenantException.class, () -> WorkflowStarter.startOnce(client, ApprovalWorkflow.class, ofB,
                wf -> WorkflowClient.start(wf::run, "T-1")));
        TenantContext.runAs(MFI_A, () -> {
            assertThrows(IllegalArgumentException.class, () -> WorkflowStarter.startOnce(client, ApprovalWorkflow.class,
                    ofB, wf -> WorkflowClient.start(wf::run, "T-1")));
            assertThrows(IllegalArgumentException.class, () -> WorkflowStarter.startOnce(client, ApprovalWorkflow.class,
                    randomId, wf -> WorkflowClient.start(wf::run, "T-1")));
        });
    }

    // ---- AC 3: activity idempotency on the Idempotency-Key ----

    @Test
    void CH16_activityRetriedAfterACrashDoesNotDoubleWrite() {
        String loanId = "LN-" + UUID.randomUUID();
        DisburseActivitiesImpl.KEYS.clear();
        DisburseActivitiesImpl.RAN.clear();
        DisburseActivitiesImpl.crashesAfterCommit = 2;
        DisburseActivitiesImpl.failuresBeforeCommit = 0;

        TenantContext.runAs(MFI_A, () -> kit.client().newWorkflowStub(DisburseWorkflow.class,
                WorkflowConventions.workflowOptions(QUEUE, WorkflowIds.forCurrentTenant("disburse", loanId))).run(loanId));

        assertEquals(3, DisburseActivitiesImpl.ATTEMPTS.get(loanId).get(), "two crashes, then success");
        assertEquals(List.of(true, false, false), DisburseActivitiesImpl.RAN);
        assertEquals(3, Collections.frequency(DisburseActivitiesImpl.KEYS, DisburseActivitiesImpl.KEYS.getFirst()),
                "every attempt carries the same Idempotency-Key");
        assertEquals(1, countAs(MFI_A, "SELECT count(*) FROM disbursement WHERE loan_id = ?", loanId));
        assertEquals(1, countAs(MFI_A, "SELECT count(*) FROM outbox WHERE aggregate_id = ?", loanId));
    }

    @Test
    void CH16_activityFailingBeforeCommitWritesOnceOnRetry() {
        String loanId = "LN-" + UUID.randomUUID();
        DisburseActivitiesImpl.RAN.clear();
        DisburseActivitiesImpl.crashesAfterCommit = 0;
        DisburseActivitiesImpl.failuresBeforeCommit = 1;

        TenantContext.runAs(MFI_A, () -> kit.client().newWorkflowStub(DisburseWorkflow.class,
                WorkflowConventions.workflowOptions(QUEUE, WorkflowIds.forCurrentTenant("disburse", loanId))).run(loanId));

        assertEquals(List.of(true), DisburseActivitiesImpl.RAN, "the rolled-back attempt left no key behind");
        assertEquals(1, countAs(MFI_A, "SELECT count(*) FROM disbursement WHERE loan_id = ?", loanId));
        assertEquals(1, countAs(MFI_A, "SELECT count(*) FROM outbox WHERE aggregate_id = ?", loanId));
    }

    @Test
    void CH16_activityIdempotencyKeyIsStableAndScoped() {
        UUID k = ActivityIdempotency.keyOf("smss", "payout:a:LN-1", "run-1", "1");
        assertEquals(k, ActivityIdempotency.keyOf("smss", "payout:a:LN-1", "run-1", "1"));
        assertNotEquals(k, ActivityIdempotency.keyOf("smss", "payout:a:LN-1", "run-1", "2"));
        assertNotEquals(k, ActivityIdempotency.keyOf("smss", "payout:a:LN-1", "run-2", "1"));
        assertNotEquals(k, ActivityIdempotency.keyOf("smss", "payout:a:LN-2", "run-1", "1"));
        assertThrows(IllegalStateException.class, ActivityIdempotency::currentKey, "outside an activity");
    }

    @Test
    void CH16_activityIdempotencyNeedsTheCallersTransactionAndATenant() {
        ActivityIdempotency idem = ActivityIdempotency.jdbc(ds, SmssClock.fixed(NOW, SmssClock.EAT));
        UUID key = UUID.randomUUID();
        TenantContext.runAs(MFI_A, () -> assertThrows(IllegalStateException.class, () -> idem.runOnce(key, () -> { })));
        assertThrows(MissingTenantException.class, () -> claim(idem, key));

        // Keys are per MFI: the same key for MFI B is a different record.
        assertTrue(TenantContext.callAs(MFI_A, () -> claim(idem, key)));
        assertFalse(TenantContext.callAs(MFI_A, () -> claim(idem, key)));
        assertTrue(TenantContext.callAs(MFI_B, () -> claim(idem, key)));
    }

    @Test
    void CH16_expiredActivityKeyIsFreeAgainAndAnHttpKeyIsAConflict() {
        UUID key = UUID.randomUUID();
        ActivityIdempotency early = ActivityIdempotency.jdbc(ds, SmssClock.fixed(NOW, SmssClock.EAT), Duration.ofMinutes(5));
        ActivityIdempotency later = ActivityIdempotency.jdbc(ds, SmssClock.fixed(NOW.plus(Duration.ofHours(1)), SmssClock.EAT));
        TenantContext.runAs(MFI_A, () -> {
            assertTrue(claim(early, key));
            assertTrue(claim(later, key), "expired key runs again");
            assertFalse(claim(later, key));

            UUID httpKey = UUID.randomUUID();
            jdbc.update("INSERT INTO idempotency_key (mfi_id, idempotency_key, request_hash, created_at, expires_at)"
                    + " VALUES (?, ?, 'sha256:abc', now(), now() + interval '1 day')", MFI_A, httpKey);
            ApiProblemException e = assertThrows(ApiProblemException.class,
                    () -> claim(later, httpKey));
            assertEquals("IDEMPOTENCY_CONFLICT", e.problem().code());
        });
        assertThrows(IllegalArgumentException.class, () -> ActivityIdempotency.jdbc(ds, SmssClock.system(), Duration.ZERO));
    }

    // ---- AC 4: conventions ----

    @Test
    void CH16_taskQueueNamingConvention() {
        assertEquals("loan-servicing.payout", TaskQueues.name("loan-servicing", "payout"));
        assertEquals("finance.period-close", TaskQueues.name("finance", "period-close"));
        assertThrows(IllegalArgumentException.class, () -> TaskQueues.name("Loan_Servicing", "payout"));
        assertThrows(IllegalArgumentException.class, () -> TaskQueues.name("finance", "period close"));
        assertThrows(IllegalArgumentException.class, () -> TaskQueues.name("finance", ""));
    }

    @Test
    void CH16_retryPolicyAndTimeoutDefaultsAreDocumentedAndOverridable() {
        RetryOptions retry = WorkflowConventions.retryOptions();
        assertEquals(WorkflowConventions.DEFAULT_INITIAL_INTERVAL, retry.getInitialInterval());
        assertEquals(WorkflowConventions.DEFAULT_MAXIMUM_INTERVAL, retry.getMaximumInterval());
        assertEquals(WorkflowConventions.DEFAULT_MAXIMUM_ATTEMPTS, retry.getMaximumAttempts());
        assertEquals(WorkflowConventions.DEFAULT_BACKOFF_COEFFICIENT, retry.getBackoffCoefficient());
        assertTrue(List.of(retry.getDoNotRetry()).contains(MissingTenantException.class.getName()));
        assertTrue(List.of(retry.getDoNotRetry()).contains(IllegalArgumentException.class.getName()));

        ActivityOptions activity = WorkflowConventions.activityOptions();
        assertEquals(WorkflowConventions.DEFAULT_START_TO_CLOSE, activity.getStartToCloseTimeout());
        assertEquals(WorkflowConventions.DEFAULT_SCHEDULE_TO_CLOSE, activity.getScheduleToCloseTimeout());
        assertEquals(retry, activity.getRetryOptions());

        ActivityOptions slow = WorkflowConventions.activityOptions(b -> b.setStartToCloseTimeout(Duration.ofMinutes(5)));
        assertEquals(Duration.ofMinutes(5), slow.getStartToCloseTimeout());
        assertEquals(WorkflowConventions.DEFAULT_SCHEDULE_TO_CLOSE, slow.getScheduleToCloseTimeout(), "others kept");

        WorkflowOptions wf = WorkflowConventions.workflowOptions(QUEUE, "payout:x");
        assertEquals(QUEUE, wf.getTaskQueue());
        assertEquals("payout:x", wf.getWorkflowId());
        assertEquals(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE, wf.getWorkflowIdReusePolicy());
        assertEquals(WorkflowConventions.DEFAULT_WORKFLOW_TASK_TIMEOUT, wf.getWorkflowTaskTimeout());
        assertEquals(null, wf.getWorkflowExecutionTimeout(), "long-lived workflows: no execution timeout by default");

        WorkflowOptions retryFailed = WorkflowConventions.workflowOptions(QUEUE, "payout:x", b -> b
                .setWorkflowIdReusePolicy(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_ALLOW_DUPLICATE_FAILED_ONLY));
        assertEquals(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_ALLOW_DUPLICATE_FAILED_ONLY,
                retryFailed.getWorkflowIdReusePolicy());
        assertEquals(QUEUE, retryFailed.getTaskQueue());
    }

    @Test
    void CH16_workerBootstrapTargetsTheComposeTemporalServer() {
        assertEquals("temporal:7233", SmssTemporal.target(Map.of()));
        assertEquals("smss", SmssTemporal.namespace(Map.of()));
        assertEquals("localhost:7233", SmssTemporal.target(Map.of(SmssTemporal.ADDRESS_ENV, "localhost:7233")));
        assertEquals("other", SmssTemporal.namespace(Map.of(SmssTemporal.NAMESPACE_ENV, "other")));
        assertEquals("smss", SmssTemporal.clientOptions("smss").getNamespace());
        assertEquals(1, SmssTemporal.clientOptions("smss").getInterceptors().length);
        assertEquals(1, SmssTemporal.workerFactoryOptions().getWorkerInterceptors().length);
        // Lazy stubs: building the client does not connect, so a service starts before Temporal is healthy.
        var stubs = SmssTemporal.serviceStubs("temporal.invalid:7233");
        try {
            WorkflowClient client = SmssTemporal.client(stubs, "smss");
            assertEquals("smss", client.getOptions().getNamespace());
            assertEquals("smss", SmssTemporal.workerFactory(client).getWorkflowClient().getOptions().getNamespace());
        } finally {
            stubs.shutdownNow();
        }
    }

    // ---- AC 5: test kit with time skipping ----

    @Test
    void CH16_testKitRunsAThirtyDayWorkflowWithTimeSkipping() {
        long wallStart = System.nanoTime();
        Instant before = kit.now();
        String result = kit.client().newWorkflowStub(ReminderWorkflow.class,
                WorkflowConventions.workflowOptions(QUEUE, "reminder-" + UUID.randomUUID())).run();
        assertTrue(result.startsWith("reminded at "), result);
        assertTrue(!kit.now().isBefore(before.plus(Duration.ofDays(30))), "test time moved 30 days: " + kit.now());
        assertTrue(Duration.ofNanos(System.nanoTime() - wallStart).compareTo(Duration.ofSeconds(30)) < 0,
                "time skipped, not waited");

        Instant t = kit.now();
        kit.sleep(Duration.ofHours(2));
        assertTrue(!kit.now().isBefore(t.plus(Duration.ofHours(2))));
        assertEquals(SmssTemporal.DEFAULT_NAMESPACE, kit.environment().getNamespace());
    }
}
