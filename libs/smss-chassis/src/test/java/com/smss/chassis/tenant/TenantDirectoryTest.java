package com.smss.chassis.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.clock.SmssClock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** FR-PLT-010: directory lookups are cached for 60 seconds [Default], invalidated on change, pluggable. */
class TenantDirectoryTest {

    private static final UUID MFI = UUID.fromString("0192ab00-0000-7000-8000-00000000000a");

    /** A clock the test moves by hand. */
    private static final class ManualClock implements SmssClock {
        Instant now = Instant.parse("2026-12-05T08:00:00Z");

        @Override
        public Instant now() {
            return now;
        }

        @Override
        public ZoneId zone() {
            return EAT;
        }
    }

    /** A directory source that counts lookups and whose answers the test changes. */
    private static final class CountingSource implements TenantDirectory {
        final Map<UUID, TenantPlacement> placements = new HashMap<>();
        final AtomicInteger lookups = new AtomicInteger();

        @Override
        public Optional<TenantPlacement> lookup(UUID mfiId) {
            lookups.incrementAndGet();
            return Optional.ofNullable(placements.get(mfiId));
        }
    }

    @Test
    void FR_PLT_010_lookupsAreCachedForSixtySecondsByDefault() {
        assertEquals(Duration.ofSeconds(60), CachingTenantDirectory.DEFAULT_TTL);
        assertEquals(Duration.ofSeconds(60), TenantDirectory.cached(TenantDirectory.pooled()).ttl());

        CountingSource source = new CountingSource();
        source.placements.put(MFI, TenantPlacement.pooled(MFI));
        ManualClock clock = new ManualClock();
        CachingTenantDirectory cache = TenantDirectory.cached(source, CachingTenantDirectory.DEFAULT_TTL, clock);

        assertEquals(TenancyLevel.POOLED, cache.lookup(MFI).orElseThrow().level());
        source.placements.put(MFI, TenantPlacement.dedicatedSchema(MFI, "svc_mfi_a"));
        clock.now = clock.now.plusSeconds(59);
        assertEquals(TenancyLevel.POOLED, cache.lookup(MFI).orElseThrow().level(), "still cached at 59 s");
        assertEquals(1, source.lookups.get());

        clock.now = clock.now.plusSeconds(1);
        assertEquals(TenancyLevel.DEDICATED_SCHEMA, cache.lookup(MFI).orElseThrow().level(), "re-read at 60 s");
        assertEquals(2, source.lookups.get());
    }

    @Test
    void FR_PLT_010_cacheIsInvalidatedOnChange() {
        CountingSource source = new CountingSource();
        source.placements.put(MFI, TenantPlacement.pooled(MFI));
        CachingTenantDirectory cache = TenantDirectory.cached(source, Duration.ofSeconds(60), new ManualClock());
        cache.lookup(MFI);

        source.placements.put(MFI, TenantPlacement.dedicatedDatabase(MFI, "mfi_a_db"));
        cache.invalidate(MFI);
        assertEquals("mfi_a_db", cache.lookup(MFI).orElseThrow().database());

        source.placements.put(MFI, TenantPlacement.pooled(MFI));
        cache.invalidateAll();
        assertEquals(TenancyLevel.POOLED, cache.lookup(MFI).orElseThrow().level());
        assertEquals(3, source.lookups.get());
    }

    @Test
    void FR_PLT_010_ttlIsConfigurableAndUnknownTenantsAreCachedToo() {
        CountingSource source = new CountingSource();
        ManualClock clock = new ManualClock();
        CachingTenantDirectory cache = TenantDirectory.cached(source, Duration.ofSeconds(5), clock);
        assertTrue(cache.lookup(MFI).isEmpty());
        assertTrue(cache.lookup(MFI).isEmpty());
        assertEquals(1, source.lookups.get());
        clock.now = clock.now.plusSeconds(5);
        cache.lookup(MFI);
        assertEquals(2, source.lookups.get());

        assertThrows(IllegalArgumentException.class, () -> TenantDirectory.cached(source, Duration.ZERO, clock));
        assertThrows(IllegalArgumentException.class, () -> TenantDirectory.cached(source, Duration.ofSeconds(-1), clock));
        assertThrows(NullPointerException.class, () -> TenantDirectory.cached(mfi -> null, Duration.ofSeconds(1), clock).lookup(MFI));
    }

    @Test
    void FR_PLT_010_placementMatchesItsTenancyLevel() {
        assertEquals(1, TenantPlacement.pooled(MFI).level().number());
        assertEquals(2, TenantPlacement.dedicatedSchema(MFI, "svc_a").level().number());
        assertEquals(3, TenantPlacement.dedicatedDatabase(MFI, "db_a").level().number());
        assertEquals("svc_x", new TenantPlacement(MFI, TenancyLevel.DEDICATED_DATABASE, "db_a", "svc_x").schema());
        assertThrows(IllegalArgumentException.class, () -> new TenantPlacement(MFI, TenancyLevel.POOLED, null, "s"));
        assertThrows(IllegalArgumentException.class, () -> new TenantPlacement(MFI, TenancyLevel.POOLED, "d", null));
        assertThrows(IllegalArgumentException.class, () -> new TenantPlacement(MFI, TenancyLevel.DEDICATED_SCHEMA, "d", "s"));
        assertThrows(IllegalArgumentException.class, () -> TenantPlacement.dedicatedSchema(MFI, null));
        assertThrows(IllegalArgumentException.class, () -> TenantPlacement.dedicatedDatabase(MFI, "Bad-Name"));
        assertThrows(IllegalArgumentException.class,
                () -> new TenantPlacement(MFI, TenancyLevel.DEDICATED_DATABASE, "db", "x;y"));
        assertEquals(TenancyLevel.POOLED, TenantDirectory.pooled().lookup(MFI).orElseThrow().level());
    }

    @Test
    void G1_globalTableRegistryIsDeclaredInCodeOrOnTheClasspath() {
        GlobalTableRegistry registry = GlobalTableRegistry.of("rule_engine.rule", "institution_iam.region");
        assertTrue(registry.contains("rule_engine", "rule"));
        assertTrue(!registry.contains("rule_engine", "decision"));
        assertEquals("[institution_iam.region, rule_engine.rule]", registry.tables().toString());
        assertTrue(registry.toString().contains("rule_engine.rule"));
        assertThrows(IllegalArgumentException.class, () -> GlobalTableRegistry.of("no_schema"));
        assertThrows(IllegalArgumentException.class, () -> GlobalTableRegistry.of("a.B"));
        assertThrows(IllegalArgumentException.class, () -> GlobalTableRegistry.of((String) null));

        // src/test/resources/META-INF/smss/global-tables declares two tables (with a comment line).
        GlobalTableRegistry fromClasspath = GlobalTableRegistry.fromClasspath();
        assertEquals("[test_svc.bank, test_svc.region]", fromClasspath.tables().toString());
    }
}
