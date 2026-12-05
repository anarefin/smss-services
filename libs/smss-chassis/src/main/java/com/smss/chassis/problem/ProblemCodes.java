package com.smss.chassis.problem;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;

/** Stable cross-service problem codes (§18.1, §16). Services add their own codes beside these. */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#03")
public final class ProblemCodes {

    public static final String SOD_VIOLATION = "SOD_VIOLATION";
    public static final String RULE_BLOCKED = "RULE_BLOCKED";
    public static final String INVALID_TRANSITION = "INVALID_TRANSITION";
    public static final String PERIOD_CLOSED = "PERIOD_CLOSED";
    public static final String IDEMPOTENCY_CONFLICT = "IDEMPOTENCY_CONFLICT";
    public static final String VERSION_CONFLICT = "VERSION_CONFLICT";

    private ProblemCodes() {
    }
}
