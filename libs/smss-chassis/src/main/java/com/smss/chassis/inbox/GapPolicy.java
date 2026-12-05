package com.smss.chassis.inbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.exceptions.ExceptionSeverity;
import java.time.Duration;
import java.util.Objects;

/**
 * How {@link OrderedInbox} treats an event that arrives out of order (§18.3, OI-17): how long it waits
 * for the gap, and the exception it raises when the gap does not fill in time. Every value is
 * configuration (the service's properties or the rule engine), never hard-coded in the service.
 *
 * @param gapTimeout how long a held event waits for the missing aggregate_seq ({@link #DEFAULT_GAP_TIMEOUT})
 * @param severity   severity of the exceptions raised
 * @param ownerRole  role that owns resolving them
 * @param sla        time allowed to resolve them (whole seconds)
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#10")
public record GapPolicy(Duration gapTimeout, ExceptionSeverity severity, String ownerRole, Duration sla) {

    /** [Default] §18.3 gap wait, 5 minutes (OI-17); configurable. */
    public static final Duration DEFAULT_GAP_TIMEOUT = Duration.ofMinutes(5);

    /** exception.Raised type for an event whose gap did not fill within the timeout. */
    public static final String GAP_EXCEPTION_TYPE = "EVENT_SEQUENCE_GAP";

    /** exception.Raised type for a new event whose aggregate_seq was already processed (OI-17 stale event). */
    public static final String STALE_EXCEPTION_TYPE = "EVENT_SEQUENCE_STALE";

    public GapPolicy {
        Objects.requireNonNull(gapTimeout, "gapTimeout");
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(ownerRole, "ownerRole");
        Objects.requireNonNull(sla, "sla");
        if (gapTimeout.isNegative() || gapTimeout.isZero()) {
            throw new IllegalArgumentException("gapTimeout must be positive: " + gapTimeout);
        }
        if (sla.isNegative() || sla.isZero()) {
            throw new IllegalArgumentException("sla must be positive: " + sla);
        }
        if (ownerRole.isBlank()) {
            throw new IllegalArgumentException("ownerRole must not be blank");
        }
    }

    /** A policy with the [Default] 5-minute gap timeout. */
    public static GapPolicy withDefaultTimeout(ExceptionSeverity severity, String ownerRole, Duration sla) {
        return new GapPolicy(DEFAULT_GAP_TIMEOUT, severity, ownerRole, sla);
    }
}
