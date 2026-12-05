package com.smss.chassis.problem;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Objects;

/**
 * Thrown from a {@code @Service} to end the request with the given {@link Problem}. When the problem
 * has no title or detail, {@link ProblemAdvice} fills them from the message catalogue in the caller's
 * language, formatting {@link #detailArgs()} into the message.
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#03")
public class ApiProblemException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** HTTP status of {@link #ruleBlocked}: 422 Unprocessable Content. */
    public static final int RULE_BLOCKED_STATUS = 422;

    private final transient Problem problem;
    private final transient Object[] detailArgs;

    public ApiProblemException(Problem problem) {
        this(problem, new Object[0]);
    }

    /**
     * A problem whose title and detail come from the catalogue for {@code code} in the caller's
     * language; {@code detailArgs} fill the message placeholders ({@code {0}}, {@code {1}}, ...).
     * Never pass personal data, SQL or internal names as arguments.
     */
    public ApiProblemException(int status, String code, Object... detailArgs) {
        this(new Problem(null, null, status, null, null, code, null, null), detailArgs);
    }

    private ApiProblemException(Problem problem, Object[] detailArgs) {
        super(Objects.requireNonNull(problem, "problem").code()
                + (problem.detail() == null ? "" : ": " + problem.detail()));
        this.problem = problem;
        this.detailArgs = detailArgs == null ? new Object[0] : detailArgs.clone();
    }

    /** RULE_BLOCKED (422) carrying the rule key and version of the blocking decision (§18.1). */
    public static ApiProblemException ruleBlocked(String ruleKey, int ruleVersion) {
        Objects.requireNonNull(ruleKey, "ruleKey");
        return new ApiProblemException(new Problem(null, null, RULE_BLOCKED_STATUS, null, null,
                ProblemCodes.RULE_BLOCKED, ruleKey, ruleVersion), new Object[] {ruleKey, ruleVersion});
    }

    public Problem problem() {
        return problem;
    }

    /** Arguments for the catalogue message; empty when none. */
    public Object[] detailArgs() {
        return detailArgs.clone();
    }
}
