package com.smss.chassis.exceptions;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;

/** FR-SHR-080 severities; on the wire in lower case ("critical", "financial", "operational"). */
@Api(stability = Stability.STABLE, since = "0.1.0")
public enum ExceptionSeverity {
    CRITICAL,
    FINANCIAL,
    OPERATIONAL;

    /** Wire value used in exception.Raised. */
    public String wireValue() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
