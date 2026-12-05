package com.smss.chassis.api;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.ProblemCodes;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Optimistic concurrency with {@code If-Match: <version>} on updates (§18.1). Responses carry the
 * record version as {@code ETag: "<version>"} ({@link #etag}); an update sends it back and the service
 * calls {@link #check} against the version it loaded before changing anything.
 * <ul>
 *   <li>missing If-Match: 428 IF_MATCH_REQUIRED</li>
 *   <li>not a single version ({@code *}, lists, non-numbers): 400 VALIDATION_FAILED</li>
 *   <li>stale version: 412 VERSION_CONFLICT</li>
 * </ul>
 * A concurrent update that slips past the check fails on the JPA {@code @Version} column, which
 * {@link com.smss.chassis.problem.ProblemAdvice} renders as 409 VERSION_CONFLICT.
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#03")
public final class IfMatch {

    /** The request header name. */
    public static final String HEADER = "If-Match";

    /** 412 Precondition Failed: the If-Match version is stale. */
    public static final int STALE_STATUS = 412;

    /** 428 Precondition Required: the update carried no If-Match. */
    public static final int REQUIRED_STATUS = 428;

    private static final Pattern VERSION = Pattern.compile("^(?:W/)?\"?(\\d{1,18})\"?$");

    private IfMatch() {
    }

    /** The version in the header; see the class comment for the refusals. */
    public static long version(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw new ApiProblemException(REQUIRED_STATUS, ProblemCodes.IF_MATCH_REQUIRED);
        }
        Matcher m = VERSION.matcher(ifMatch.strip());
        if (!m.matches()) {
            throw new ApiProblemException(400, ProblemCodes.VALIDATION_FAILED);
        }
        return Long.parseLong(m.group(1));
    }

    /** Refuses the update unless the header names {@code currentVersion}. */
    public static void check(String ifMatch, long currentVersion) {
        if (version(ifMatch) != currentVersion) {
            throw new ApiProblemException(STALE_STATUS, ProblemCodes.VERSION_CONFLICT);
        }
    }

    /** The {@code ETag} value for a record version: {@code "5"}. */
    public static String etag(long version) {
        return "\"" + version + "\"";
    }
}
