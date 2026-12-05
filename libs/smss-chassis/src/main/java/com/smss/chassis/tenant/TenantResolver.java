package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.auth.CallerIdentity;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.Problem;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Tenant context resolver (FR-PLT-010, §18.1): the tenant is read from the verified caller's token
 * only, its placement is checked in the tenant directory, and the work runs with that tenant in
 * {@link TenantContext}. A mfi_id in a path or body never sets the tenant; it must match the token
 * ({@link #requireMatchesToken}). The inbound security setup (smss-chassis#08) calls
 * {@link #callAs} once per request with the {@link CallerIdentity} it built from the JWT.
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#02")
public final class TenantResolver {

    /** Problem code (403): a mfi_id in the path or body differs from the token's tenant. */
    public static final String TENANT_MISMATCH = "TENANT_MISMATCH";

    /** Problem code (403): the token's tenant is not in the tenant directory. */
    public static final String TENANT_UNKNOWN = "TENANT_UNKNOWN";

    private final TenantDirectory directory;

    /** {@code directory} should be {@link TenantDirectory#cached cached}. */
    public TenantResolver(TenantDirectory directory) {
        this.directory = Objects.requireNonNull(directory, "directory");
    }

    /**
     * The placement of the caller's tenant. Throws {@link MissingTenantException} when the token
     * carries no tenant and {@link ApiProblemException} ({@value #TENANT_UNKNOWN}) when the directory
     * does not know it.
     */
    public TenantPlacement resolve(CallerIdentity caller) {
        UUID mfiId = Objects.requireNonNull(caller, "caller").mfiId();
        if (mfiId == null) {
            throw new MissingTenantException();
        }
        return directory.lookup(mfiId).orElseThrow(() -> new ApiProblemException(new Problem(null, "Forbidden", 403,
                "The institution of this token is not available.", null, TENANT_UNKNOWN, null, null)));
    }

    /** Calls {@code work} with the caller's token tenant as {@link TenantContext}, then restores it. */
    public <T> T callAs(CallerIdentity caller, Supplier<T> work) {
        return TenantContext.callAs(resolve(caller).mfiId(), work);
    }

    /** Runs {@code work} with the caller's token tenant as {@link TenantContext}, then restores it. */
    public void runAs(CallerIdentity caller, Runnable work) {
        TenantContext.runAs(resolve(caller).mfiId(), work);
    }

    /**
     * §18.1: a mfi_id given in a path or body is ignored for authorisation and must match the token.
     * {@code null} (not given) passes; a different value fails with {@value #TENANT_MISMATCH} (403),
     * without echoing it; without a tenant context {@link MissingTenantException} is thrown.
     */
    public static void requireMatchesToken(UUID claimedMfiId) {
        UUID tokenTenant = TenantContext.require();
        if (claimedMfiId != null && !claimedMfiId.equals(tokenTenant)) {
            throw new ApiProblemException(new Problem(null, "Forbidden", 403,
                    "The mfi_id in the request does not match the caller's institution.", null, TENANT_MISMATCH, null, null));
        }
    }
}
