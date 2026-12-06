package com.smss.chassis.event;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;

/** Event types owned by smss-chassis; schemas in {@code libs/smss-chassis/contracts/events/}. */
@Api(stability = Stability.STABLE, since = "0.1.0")
public final class EventTypes {

    /** D-04; schema ExceptionRaised.json, version 1. */
    public static final String EXCEPTION_RAISED = "exception.Raised";

    /** D-04; schema ExceptionResolved.json, version 1. */
    public static final String EXCEPTION_RESOLVED = "exception.Resolved";

    /** D-23; schema UsageReported.json, version 1. */
    public static final String USAGE_REPORTED = "platform.UsageReported";

    private EventTypes() {
    }
}
