package com.smss.chassis.problem;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Objects;

/** Thrown from a {@code @Service} to end the request with the given {@link Problem}. */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#03")
public class ApiProblemException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient Problem problem;

    public ApiProblemException(Problem problem) {
        super(Objects.requireNonNull(problem, "problem").code() + ": " + problem.detail());
        this.problem = problem;
    }

    public Problem problem() {
        return problem;
    }
}
