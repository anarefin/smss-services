package com.smss.chassis.workflow;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Objects;

/**
 * Result of {@link WorkflowStarter#startOnce}: the workflow and run, and whether this call started it
 * ({@code false}: the business key already had a workflow and this is its run).
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#16")
public record StartedWorkflow(String workflowId, String runId, boolean started) {

    public StartedWorkflow {
        Objects.requireNonNull(workflowId, "workflowId");
        Objects.requireNonNull(runId, "runId");
    }
}
