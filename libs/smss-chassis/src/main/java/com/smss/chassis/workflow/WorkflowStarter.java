package com.smss.chassis.workflow;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.tenant.TenantContext;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowOptions;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

/**
 * Starts a workflow once per business key (smss-chassis#16). The ID must come from {@link WorkflowIds}
 * for the current tenant; a start for an ID that already has a workflow (running, or closed under the
 * default REJECT_DUPLICATE reuse policy) returns that workflow's run instead of a second workflow.
 *
 * <pre>{@code
 * StartedWorkflow run = WorkflowStarter.startOnce(client, PayoutWorkflow.class,
 *         WorkflowConventions.workflowOptions(queue, WorkflowIds.forCurrentTenant("payout", loanId)),
 *         wf -> WorkflowClient.start(wf::run, request));
 * }</pre>
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#16")
public final class WorkflowStarter {

    private WorkflowStarter() {
    }

    /**
     * Starts {@code workflowInterface} with {@code options} through {@code start} (typically
     * {@code wf -> WorkflowClient.start(wf::run, args)}), or returns the existing run of its ID.
     *
     * @throws com.smss.chassis.tenant.MissingTenantException without a current tenant
     * @throws IllegalArgumentException when the workflow ID was not built by {@link WorkflowIds} for the
     *         current tenant
     */
    public static <W> StartedWorkflow startOnce(WorkflowClient client, Class<W> workflowInterface,
            WorkflowOptions options, Function<W, WorkflowExecution> start) {
        Objects.requireNonNull(client, "client");
        Objects.requireNonNull(workflowInterface, "workflowInterface");
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(start, "start");
        UUID mfiId = TenantContext.require();
        String id = options.getWorkflowId();
        if (!WorkflowIds.mfiOf(id).filter(mfiId::equals).isPresent()) {
            throw new IllegalArgumentException("workflow ID must be WorkflowIds.of(type, <current MFI>, businessKey): " + id);
        }
        W stub = client.newWorkflowStub(workflowInterface, options);
        try {
            WorkflowExecution execution = start.apply(stub);
            return new StartedWorkflow(execution.getWorkflowId(), execution.getRunId(), true);
        } catch (WorkflowExecutionAlreadyStarted e) {
            return new StartedWorkflow(e.getExecution().getWorkflowId(), e.getExecution().getRunId(), false);
        }
    }
}
