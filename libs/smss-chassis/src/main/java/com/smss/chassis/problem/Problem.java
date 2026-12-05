package com.smss.chassis.problem;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Objects;

/**
 * Body of an RFC 9457 {@code application/problem+json} error (§18.1): the standard members plus the
 * stable SMSS {@code code} and, when a rule blocked the request, the rule key and version.
 * {@link ProblemAdvice} renders it; {@link ProblemMessages} fills a missing title and detail.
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

    /** RFC 9457 default {@code type} when none is given. */
    public static final String ABOUT_BLANK = "about:blank";

    /**
     * The JSON members in wire order: {@code type} (default {@value #ABOUT_BLANK}), {@code title},
     * {@code status}, {@code detail}, {@code instance}, {@code code}, {@code rule_key},
     * {@code rule_version}. Members that are {@code null} are left out.
     */
    public java.util.Map<String, Object> toWireMap() {
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("type", type == null ? ABOUT_BLANK : type);
        putIfPresent(m, "title", title);
        m.put("status", status);
        putIfPresent(m, "detail", detail);
        putIfPresent(m, "instance", instance);
        m.put("code", code);
        putIfPresent(m, "rule_key", ruleKey);
        putIfPresent(m, "rule_version", ruleVersion);
        return m;
    }

    private static void putIfPresent(java.util.Map<String, Object> m, String key, Object value) {
        if (value != null) {
            m.put(key, value);
        }
    }
}
