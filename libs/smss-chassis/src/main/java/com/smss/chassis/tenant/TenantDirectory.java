package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Lookup source for MFI placements (FR-PLT-010). Pluggable: a service binds it to the institution-iam
 * tenant directory contract once published, and wraps it with {@link #cached(TenantDirectory)} so
 * lookups are cached for 60 seconds [Default] and invalidated on change.
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#02")
@FunctionalInterface
public interface TenantDirectory {

    /** The placement of {@code mfiId}, or empty when the directory does not know the MFI. */
    Optional<TenantPlacement> lookup(UUID mfiId);

    /** Every MFI at level 1: the directory for a service before it is bound to institution-iam. */
    static TenantDirectory pooled() {
        return mfiId -> Optional.of(TenantPlacement.pooled(mfiId));
    }

    /** {@code source} cached for {@link CachingTenantDirectory#DEFAULT_TTL} on the system clock. */
    static CachingTenantDirectory cached(TenantDirectory source) {
        return new CachingTenantDirectory(source, CachingTenantDirectory.DEFAULT_TTL, SmssClock.system());
    }

    /** {@code source} cached for {@code ttl} (configurable [Default], OI-06) on {@code clock}. */
    static CachingTenantDirectory cached(TenantDirectory source, Duration ttl, SmssClock clock) {
        return new CachingTenantDirectory(source, ttl, clock);
    }
}
