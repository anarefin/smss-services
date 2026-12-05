package com.smss.chassis.internal;

import com.smss.chassis.tenant.TenantContext;
import io.temporal.activity.ActivityExecutionContext;
import io.temporal.api.common.v1.Payload;
import io.temporal.common.converter.DefaultDataConverter;
import io.temporal.common.interceptors.ActivityInboundCallsInterceptor;
import io.temporal.common.interceptors.Header;
import io.temporal.common.interceptors.WorkerInterceptorBase;
import io.temporal.common.interceptors.WorkflowClientCallsInterceptor;
import io.temporal.common.interceptors.WorkflowClientCallsInterceptorBase;
import io.temporal.common.interceptors.WorkflowClientInterceptorBase;
import io.temporal.common.interceptors.WorkflowInboundCallsInterceptor;
import io.temporal.common.interceptors.WorkflowInboundCallsInterceptorBase;
import io.temporal.common.interceptors.WorkflowOutboundCallsInterceptor;
import io.temporal.common.interceptors.WorkflowOutboundCallsInterceptorBase;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Not public API. Carries {@link TenantContext} through Temporal (smss-chassis#16) in the header
 * {@value #HEADER}: client start / signal-with-start → workflow → activities, local activities, child
 * workflows and continue-as-new. Workflow and activity code runs inside
 * {@link TenantContext#callAs}, so the tenant is restored when the call ends and never leaks to the next
 * task on a reused worker thread; without the header the code runs with no tenant (zero rows, FR-PLT-012).
 */
public final class TenantWorkflowInterceptors {

    /** Temporal header carrying the MFI id as a JSON string. */
    public static final String HEADER = "smss-mfi-id";

    private TenantWorkflowInterceptors() {
    }

    /** Reads the tenant from a Temporal header; empty when the header is absent. */
    public static Optional<UUID> read(Header header) {
        Payload payload = header == null ? null : header.getValues().get(HEADER);
        if (payload == null) {
            return Optional.empty();
        }
        String value = DefaultDataConverter.STANDARD_INSTANCE.fromPayload(payload, String.class, String.class);
        return Optional.of(UUID.fromString(value));
    }

    /** Writes {@code mfiId} (when present) into an outbound Temporal header. */
    public static void write(Header header, Optional<UUID> mfiId) {
        mfiId.ifPresent(id -> header.putAll(Map.of(HEADER,
                DefaultDataConverter.STANDARD_INSTANCE.toPayload(id.toString()).orElseThrow()), false));
    }

    private static <T> T within(Optional<UUID> mfiId, Supplier<T> work) {
        return mfiId.isPresent() ? TenantContext.callAs(mfiId.get(), work) : work.get();
    }

    /** Client side: the caller's current tenant goes into the start header. */
    public static final class Client extends WorkflowClientInterceptorBase {
        @Override
        public WorkflowClientCallsInterceptor workflowClientCallsInterceptor(WorkflowClientCallsInterceptor next) {
            return new WorkflowClientCallsInterceptorBase(next) {
                @Override
                public WorkflowStartOutput start(WorkflowStartInput input) {
                    write(input.getHeader(), TenantContext.current());
                    return super.start(input);
                }

                @Override
                public WorkflowSignalWithStartOutput signalWithStart(WorkflowSignalWithStartInput input) {
                    write(input.getWorkflowStartInput().getHeader(), TenantContext.current());
                    return super.signalWithStart(input);
                }
            };
        }
    }

    /** Worker side: workflows and activities run with the tenant of their header. */
    public static final class Worker extends WorkerInterceptorBase {
        @Override
        public WorkflowInboundCallsInterceptor interceptWorkflow(WorkflowInboundCallsInterceptor next) {
            return new WorkflowInbound(next);
        }

        @Override
        public ActivityInboundCallsInterceptor interceptActivity(ActivityInboundCallsInterceptor next) {
            return new ActivityInbound(next);
        }
    }

    /** One per workflow execution: remembers the tenant of the start header for the outbound calls. */
    private static final class WorkflowInbound extends WorkflowInboundCallsInterceptorBase {
        private Optional<UUID> mfiId = Optional.empty();

        WorkflowInbound(WorkflowInboundCallsInterceptor next) {
            super(next);
        }

        @Override
        public void init(WorkflowOutboundCallsInterceptor outbound) {
            super.init(new WorkflowOutbound(outbound, () -> mfiId));
        }

        @Override
        public WorkflowOutput execute(WorkflowInput input) {
            mfiId = read(input.getHeader());
            return within(mfiId, () -> super.execute(input));
        }

        @Override
        public void handleSignal(SignalInput input) {
            within(mfiId, () -> {
                super.handleSignal(input);
                return null;
            });
        }

        @Override
        public UpdateOutput executeUpdate(UpdateInput input) {
            return within(mfiId, () -> super.executeUpdate(input));
        }
    }

    private static final class WorkflowOutbound extends WorkflowOutboundCallsInterceptorBase {
        private final Supplier<Optional<UUID>> mfiId;

        WorkflowOutbound(WorkflowOutboundCallsInterceptor next, Supplier<Optional<UUID>> mfiId) {
            super(next);
            this.mfiId = mfiId;
        }

        @Override
        public <R> ActivityOutput<R> executeActivity(ActivityInput<R> input) {
            write(input.getHeader(), mfiId.get());
            return super.executeActivity(input);
        }

        @Override
        public <R> LocalActivityOutput<R> executeLocalActivity(LocalActivityInput<R> input) {
            write(input.getHeader(), mfiId.get());
            return super.executeLocalActivity(input);
        }

        @Override
        public <R> ChildWorkflowOutput<R> executeChildWorkflow(ChildWorkflowInput<R> input) {
            write(input.getHeader(), mfiId.get());
            return super.executeChildWorkflow(input);
        }

        @Override
        public void continueAsNew(ContinueAsNewInput input) {
            write(input.getHeader(), mfiId.get());
            super.continueAsNew(input);
        }
    }

    private static final class ActivityInbound implements ActivityInboundCallsInterceptor {
        private final ActivityInboundCallsInterceptor next;

        ActivityInbound(ActivityInboundCallsInterceptor next) {
            this.next = next;
        }

        @Override
        public void init(ActivityExecutionContext context) {
            next.init(context);
        }

        @Override
        public ActivityOutput execute(ActivityInput input) {
            return within(read(input.getHeader()), () -> next.execute(input));
        }
    }
}
