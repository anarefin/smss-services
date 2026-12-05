package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The current MFI (tenant) of this thread (FR-PLT-010). Set from the caller's token by the inbound
 * security setup, or from an event envelope's {@code mfi_id} by the inbox helper; every database
 * connection applies it as {@code app.mfi_id} (see {@link TenantDataSource}).
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public final class TenantContext {

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    /** The current tenant, or empty when none is set (a query then returns zero rows, FR-PLT-012). */
    public static Optional<UUID> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    /** The current tenant; throws {@link MissingTenantException} when none is set. */
    public static UUID require() {
        UUID mfiId = CURRENT.get();
        if (mfiId == null) {
            throw new MissingTenantException();
        }
        return mfiId;
    }

    /** Runs {@code work} with {@code mfiId} as the tenant, then restores the previous tenant. */
    public static void runAs(UUID mfiId, Runnable work) {
        Objects.requireNonNull(work, "work");
        callAs(mfiId, () -> {
            work.run();
            return null;
        });
    }

    /** Calls {@code work} with {@code mfiId} as the tenant, then restores the previous tenant. */
    public static <T> T callAs(UUID mfiId, Supplier<T> work) {
        Objects.requireNonNull(mfiId, "mfiId");
        Objects.requireNonNull(work, "work");
        UUID previous = CURRENT.get();
        CURRENT.set(mfiId);
        try {
            return work.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }
}
