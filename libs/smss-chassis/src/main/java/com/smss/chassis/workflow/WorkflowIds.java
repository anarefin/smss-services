package com.smss.chassis.workflow;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.tenant.TenantContext;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic workflow IDs from business keys (smss-chassis#16): {@code <workflow-type>:<mfi_id>:<business-key>},
 * for example {@code payout:0192...:LN-2026-0001}. The same business key of the same MFI always gives the
 * same ID, so a second start finds the first workflow ({@link WorkflowStarter#startOnce}); the MFI in the
 * ID keeps two MFIs' equal business keys apart.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#16")
public final class WorkflowIds {

    /** Lower-case kebab-case workflow type, for example {@code payout}, {@code period-close}. */
    public static final Pattern TYPE = Pattern.compile("[a-z][a-z0-9]*(-[a-z0-9]+)*");

    /** Business key: 1-200 characters from {@code A-Z a-z 0-9 . _ ~ / -}. */
    public static final Pattern BUSINESS_KEY = Pattern.compile("[A-Za-z0-9._~/-]{1,200}");

    private static final Pattern ID = Pattern.compile("(?:" + TYPE.pattern() + "):(?<mfi>[0-9a-f-]{36}):.+");

    private WorkflowIds() {
    }

    /** The workflow ID of {@code businessKey} for {@code mfiId}. */
    public static String of(String workflowType, UUID mfiId, String businessKey) {
        Objects.requireNonNull(mfiId, "mfiId");
        if (workflowType == null || workflowType.length() > 63 || !TYPE.matcher(workflowType).matches()) {
            throw new IllegalArgumentException("workflow type must be lower-case kebab-case (max 63): " + workflowType);
        }
        if (businessKey == null || !BUSINESS_KEY.matcher(businessKey).matches()) {
            throw new IllegalArgumentException("business key must be 1-200 characters of A-Z a-z 0-9 . _ ~ / -");
        }
        return workflowType + ":" + mfiId + ":" + businessKey;
    }

    /** The workflow ID of {@code businessKey} for the current tenant ({@link TenantContext#require()}). */
    public static String forCurrentTenant(String workflowType, String businessKey) {
        return of(workflowType, TenantContext.require(), businessKey);
    }

    /** The MFI of an ID built by {@link #of}; empty for any other ID. */
    public static Optional<UUID> mfiOf(String workflowId) {
        if (workflowId == null) {
            return Optional.empty();
        }
        Matcher m = ID.matcher(workflowId);
        if (!m.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(m.group("mfi")));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
