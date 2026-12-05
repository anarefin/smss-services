package com.smss.chassis.workflow;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.TenantWorkflowInterceptors;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.common.interceptors.WorkerInterceptor;
import io.temporal.common.interceptors.WorkflowClientInterceptor;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.WorkerFactory;
import io.temporal.worker.WorkerFactoryOptions;
import java.util.Map;
import java.util.Objects;

/**
 * Worker bootstrap against the Compose Temporal server (D-14, D-24, D-32 d): a {@link WorkflowClient}
 * and a {@link WorkerFactory} with the chassis tenant interceptors installed, so the caller's
 * {@link com.smss.chassis.tenant.TenantContext} travels from the start call into the workflow and on to
 * every activity, local activity, child workflow and continue-as-new. Activities without a tenant run
 * with none (zero rows through the tenant-scoped {@code DataSource}).
 *
 * <pre>{@code
 * WorkflowServiceStubs stubs = SmssTemporal.serviceStubs(SmssTemporal.target(System.getenv()));
 * WorkflowClient client = SmssTemporal.client(stubs, SmssTemporal.namespace(System.getenv()));
 * WorkerFactory factory = SmssTemporal.workerFactory(client);
 * Worker worker = factory.newWorker(TaskQueues.name("loan-servicing", "payout"));
 * worker.registerWorkflowImplementationTypes(PayoutWorkflowImpl.class);
 * worker.registerActivitiesImplementations(payoutActivities);   // a bean calling @Service classes
 * factory.start();                                                // on ApplicationReadyEvent; shutdown() on close
 * }</pre>
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#16")
public final class SmssTemporal {

    /** Environment variable with the Temporal frontend address. */
    public static final String ADDRESS_ENV = "TEMPORAL_ADDRESS";

    /** Environment variable with the Temporal namespace. */
    public static final String NAMESPACE_ENV = "TEMPORAL_NAMESPACE";

    /** The Compose Temporal frontend on the internal network (deploy/docker-compose.yml, service {@code temporal}). */
    public static final String DEFAULT_TARGET = "temporal:7233";

    /** The namespace the Compose Temporal server creates ({@code DEFAULT_NAMESPACE: smss}). */
    public static final String DEFAULT_NAMESPACE = "smss";

    /** Temporal header that carries the MFI id. */
    public static final String TENANT_HEADER = TenantWorkflowInterceptors.HEADER;

    private SmssTemporal() {
    }

    /** {@value #ADDRESS_ENV} from {@code env}, else {@value #DEFAULT_TARGET}. */
    public static String target(Map<String, String> env) {
        String value = env.get(ADDRESS_ENV);
        return value == null || value.isBlank() ? DEFAULT_TARGET : value.trim();
    }

    /** {@value #NAMESPACE_ENV} from {@code env}, else {@value #DEFAULT_NAMESPACE}. */
    public static String namespace(Map<String, String> env) {
        String value = env.get(NAMESPACE_ENV);
        return value == null || value.isBlank() ? DEFAULT_NAMESPACE : value.trim();
    }

    /** Lazily connecting service stubs: the service starts even while Temporal is still coming up. */
    public static WorkflowServiceStubs serviceStubs(String target) {
        Objects.requireNonNull(target, "target");
        return WorkflowServiceStubs.newServiceStubs(WorkflowServiceStubsOptions.newBuilder().setTarget(target).build());
    }

    /** Client interceptor putting the current tenant into the start header (compose with your own if needed). */
    public static WorkflowClientInterceptor tenantClientInterceptor() {
        return new TenantWorkflowInterceptors.Client();
    }

    /** Worker interceptor running workflows and activities with the tenant of their header. */
    public static WorkerInterceptor tenantWorkerInterceptor() {
        return new TenantWorkflowInterceptors.Worker();
    }

    /** Client options for {@code namespace} with the tenant client interceptor. */
    public static WorkflowClientOptions clientOptions(String namespace) {
        Objects.requireNonNull(namespace, "namespace");
        return WorkflowClientOptions.newBuilder()
                .setNamespace(namespace)
                .setInterceptors(tenantClientInterceptor())
                .build();
    }

    /** Worker factory options with the tenant worker interceptor. */
    public static WorkerFactoryOptions workerFactoryOptions() {
        return WorkerFactoryOptions.newBuilder().setWorkerInterceptors(tenantWorkerInterceptor()).build();
    }

    /** A workflow client for {@code namespace} with the tenant client interceptor. */
    public static WorkflowClient client(WorkflowServiceStubs stubs, String namespace) {
        return WorkflowClient.newInstance(Objects.requireNonNull(stubs, "stubs"), clientOptions(namespace));
    }

    /** A worker factory on {@code client} with the tenant worker interceptor. */
    public static WorkerFactory workerFactory(WorkflowClient client) {
        return WorkerFactory.newInstance(Objects.requireNonNull(client, "client"), workerFactoryOptions());
    }
}
