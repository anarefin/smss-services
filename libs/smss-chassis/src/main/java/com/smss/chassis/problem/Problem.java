package com.smss.chassis.problem;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Objects;

/**
 * Body of an RFC 9457 {@code application/problem+json} error (§18.1): the standard members plus the
 * stable SMSS {@code code} and, when a rule blocked the request, the rule key and version.
 * The {@code @RestControllerAdvice} base that renders it arrives with smss-chassis#03.
 *
 * @param type        problem type URI, or {@code null} for "about:blank"
 * @param detail      message in the caller's language
 * @param ruleKey     rule key when a rule blocked the request, else {@code null}
 * @param ruleVersion rule version with {@code ruleKey}, else {@code null}
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#03")
public record Problem(
        String type,
        String title,
        int status,
        String detail,
        String instance,
        String code,
        String ruleKey,
        Integer ruleVersion) {

    /** RFC 9457 media type. */
    public static final String MEDIA_TYPE = "application/problem+json";

    public Problem {
        Objects.requireNonNull(code, "code");
        if (status < 400 || status > 599) {
            throw new IllegalArgumentException("problem status must be 4xx or 5xx: " + status);
        }
        if ((ruleKey == null) != (ruleVersion == null)) {
            throw new IllegalArgumentException("ruleKey and ruleVersion go together");
        }
    }
}
