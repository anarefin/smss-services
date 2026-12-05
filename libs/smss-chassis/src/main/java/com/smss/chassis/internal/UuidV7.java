package com.smss.chassis.internal;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.UUID;

/**
 * Not public API. RFC 9562 UUID version 7 (time-ordered): 48-bit Unix milliseconds, then a 12-bit
 * counter that keeps ids strictly increasing within this JVM even when the clock stands still or
 * steps back, then 62 random bits.
 */
public final class UuidV7 {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static long lastMillis = Long.MIN_VALUE;
    private static int counter;

    private UuidV7() {
    }

    /** A new version 7 UUID for {@code time}, greater than every id this JVM issued before. */
    public static synchronized UUID next(Instant time) {
        long millis = time.toEpochMilli();
        if (millis > lastMillis) {
            lastMillis = millis;
            counter = RANDOM.nextInt(0x400); // leaves room to count up within the millisecond
        } else if (++counter > 0xFFF) {
            lastMillis++;
            counter = 0;
        }
        long msb = (lastMillis << 16) | 0x7000L | counter;
        long lsb = (RANDOM.nextLong() & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L;
        return new UUID(msb, lsb);
    }

    /** The Unix millisecond timestamp of a version 7 UUID. */
    public static long millis(UUID uuid) {
        return uuid.getMostSignificantBits() >>> 16;
    }
}
