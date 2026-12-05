package com.smss.chassis.workflow;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.regex.Pattern;

/**
 * Task queue naming convention (smss-chassis#16): {@code <service>.<purpose>}, both lower-case
 * kebab-case, for example {@code loan-servicing.payout} or {@code finance.period-close}. One queue per
 * service and purpose; a service never polls another service's queue (one owner per record).
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#16")
public final class TaskQueues {

    private static final Pattern PART = Pattern.compile("[a-z][a-z0-9]*(-[a-z0-9]+)*");

    private TaskQueues() {
    }

    /** The task queue of {@code service} (its package name) for {@code purpose}. */
    public static String name(String service, String purpose) {
        return check("service", service) + "." + check("purpose", purpose);
    }

    private static String check(String kind, String value) {
        if (value == null || value.length() > 63 || !PART.matcher(value).matches()) {
            throw new IllegalArgumentException(kind + " must be lower-case kebab-case (max 63): " + value);
        }
        return value;
    }
}
