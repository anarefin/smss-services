package com.smss.chassis.problem;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;

/**
 * Stable cross-service problem codes (§18.1, §16). Services add their own codes beside these.
 * Every code here has an English and a Kiswahili message in the chassis catalogue
 * ({@link ProblemMessages}).
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#03")
public final class ProblemCodes {

    /** Maker and checker are the same person (segregation of duties). */
    public static final String SOD_VIOLATION = "SOD_VIOLATION";
    /** A rule-engine decision blocked the request; the problem carries the rule key and version. */
    public static final String RULE_BLOCKED = "RULE_BLOCKED";
    /** The record's current state does not allow this transition. */
    public static final String INVALID_TRANSITION = "INVALID_TRANSITION";
    /** The accounting period is closed. */
    public static final String PERIOD_CLOSED = "PERIOD_CLOSED";
    /** The Idempotency-Key was already used with a different request body (409). */
    public static final String IDEMPOTENCY_CONFLICT = "IDEMPOTENCY_CONFLICT";
    /** A state-changing POST/PATCH arrived without a UUID Idempotency-Key header (400, smss-chassis#06). */
    public static final String IDEMPOTENCY_KEY_REQUIRED = "IDEMPOTENCY_KEY_REQUIRED";
    /** The If-Match version is stale (412) or a concurrent update won (409). */
    public static final String VERSION_CONFLICT = "VERSION_CONFLICT";

    /** An update arrived without If-Match (428). */
    public static final String IF_MATCH_REQUIRED = "IF_MATCH_REQUIRED";
    /** Bad limit (outside 1..500) or an unreadable cursor (400). */
    public static final String INVALID_PAGINATION = "INVALID_PAGINATION";
    /** The request body, a parameter or a header failed validation or could not be read (400). */
    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    /** No valid credentials (401). */
    public static final String UNAUTHENTICATED = "UNAUTHENTICATED";
    /** Authenticated but not allowed (403). */
    public static final String FORBIDDEN = "FORBIDDEN";
    /** The resource does not exist or is not visible to the caller's MFI (404). */
    public static final String NOT_FOUND = "NOT_FOUND";
    /** HTTP method not supported on this path (405). */
    public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";
    /** No acceptable representation (406). */
    public static final String NOT_ACCEPTABLE = "NOT_ACCEPTABLE";
    /** Request content type not supported (415). */
    public static final String UNSUPPORTED_MEDIA_TYPE = "UNSUPPORTED_MEDIA_TYPE";
    /** The request body is over the configured cap of the Idempotency-Key filter (413, smss-chassis#06). */
    public static final String REQUEST_TOO_LARGE = "REQUEST_TOO_LARGE";
    /** Rate limit hit (429). */
    public static final String RATE_LIMITED = "RATE_LIMITED";
    /** Any other client error without a more specific code (4xx). */
    public static final String REQUEST_REJECTED = "REQUEST_REJECTED";
    /** Unexpected server error (5xx); details are only in the server log. */
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";

    private ProblemCodes() {
    }
}
