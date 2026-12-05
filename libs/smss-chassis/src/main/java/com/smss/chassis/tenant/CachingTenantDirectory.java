package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * A {@link TenantDirectory} that caches each lookup (found or not) for a TTL, 60 seconds by default
 * (FR-PLT-010 [Default]). Call {@link #invalidate(UUID)} when the directory reports a change (for
 * example on an institution-iam placement event) so the next lookup reads the source again.
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#02")
public final class CachingTenantDirectory implements TenantDirectory {

    /** FR-PLT-010 [Default] cache lifetime. */
    public static final Duration DEFAULT_TTL = Duration.ofSeconds(60);

    private record Entry(Optional<TenantPlacement> placement, Instant expiresAt) {
    }

    private final TenantDirectory source;
    private final Duration ttl;
    private final SmssClock clock;
    private final ConcurrentMap<UUID, Entry> entries = new ConcurrentHashMap<>();

    public CachingTenantDirectory(TenantDirectory source, Duration ttl, SmssClock clock) {
        this.source = Objects.requireNonNull(source, "source");
        this.ttl = Objects.requireNonNull(ttl, "ttl");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("ttl must be positive: " + ttl);
        }
    }

    @Override
    public Optional<TenantPlacement> lookup(UUID mfiId) {
        Objects.requireNonNull(mfiId, "mfiId");
        Instant now = clock.now();
        Entry entry = entries.get(mfiId);
        if (entry == null || !now.isBefore(entry.expiresAt())) {
            entry = new Entry(Objects.requireNonNull(source.lookup(mfiId), "directory returned null"), now.plus(ttl));
            entries.put(mfiId, entry);
        }
        return entry.placement();
    }

    /** The source's {@link TenantDirectory#placements()}, read through on every call (jobs only). */
    @Override
    public Collection<TenantPlacement> placements() {
        return Objects.requireNonNull(source.placements(), "directory returned null placements");
    }

    /** Drops the cached placement of {@code mfiId}: the directory changed it. */
    public void invalidate(UUID mfiId) {
        entries.remove(mfiId);
    }

    /** Drops every cached placement. */
    public void invalidateAll() {
        entries.clear();
    }

    /** The configured cache lifetime. */
    public Duration ttl() {
        return ttl;
    }
}
