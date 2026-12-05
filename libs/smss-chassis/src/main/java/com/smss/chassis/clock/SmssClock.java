package com.smss.chassis.clock;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/**
 * The one clock every service and chassis component reads business time through (SIM-007).
 * {@link #system()} follows real time; the simulated clock that follows provider-sim's advanced time
 * in Dev, Test and Demo arrives with smss-chassis#11 as an additional factory.
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#11")
public interface SmssClock {

    /** Business time zone for dates and display: East Africa Time (§17.1). */
    ZoneId EAT = ZoneId.of("Africa/Dar_es_Salaam");

    /** Current instant (stored as UTC timestamptz). */
    Instant now();

    /** Zone that {@link #today()} uses. */
    ZoneId zone();

    /** Current business date in {@link #zone()}. */
    default LocalDate today() {
        return LocalDate.ofInstant(now(), zone());
    }

    /** This clock as a {@link java.time.Clock}, for libraries that take one. */
    default Clock asJavaClock() {
        return new Clock() {
            @Override
            public ZoneId getZone() {
                return zone();
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return Clock.fixed(now(), zone);
            }

            @Override
            public Instant instant() {
                return now();
            }
        };
    }

    /** Real time in East Africa Time. */
    static SmssClock system() {
        return fixedZone(Clock.system(EAT));
    }

    /** A clock stopped at {@code instant}, for tests. */
    static SmssClock fixed(Instant instant, ZoneId zone) {
        return fixedZone(Clock.fixed(instant, zone));
    }

    private static SmssClock fixedZone(Clock clock) {
        Objects.requireNonNull(clock, "clock");
        return new SmssClock() {
            @Override
            public Instant now() {
                return clock.instant();
            }

            @Override
            public ZoneId zone() {
                return clock.getZone();
            }

            @Override
            public String toString() {
                return "SmssClock[" + clock + "]";
            }
        };
    }
}
