package com.smss.chassis.correlation;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.slf4j.MDC;

/**
 * The correlation ID of the current unit of work (D-14, §18.3 {@code correlation_id}: "ptx or request
 * id"). It travels between services in the {@value #HEADER} header (the request id APISIX sets at the
 * edge) and lives in the SLF4J MDC under {@value #MDC_KEY}, next to the OpenTelemetry {@code traceId},
 * so every log line can carry both ({@link #LOG_PATTERN}). Inbound requests get it from
 * {@link CorrelationIdFilter}; schedulers and event consumers set it with {@link #callWith} /
 * {@link #runWith} (for example from the envelope's {@code correlation_id}). Outbound calls made with
 * {@code ServiceRestClients} send it on.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#08")
public final class CorrelationId {

    /** HTTP header carrying the correlation ID between services (the request id set by APISIX). */
    public static final String HEADER = "X-Request-Id";

    /** MDC key of the correlation ID. */
    public static final String MDC_KEY = "correlation_id";

    /** MDC key of the trace ID, as written by Micrometer Tracing (OpenTelemetry bridge). */
    public static final String TRACE_ID_MDC_KEY = "traceId";

    /** MDC key of the span ID, as written by Micrometer Tracing. */
    public static final String SPAN_ID_MDC_KEY = "spanId";

    /**
     * Logback pattern fragment with trace ID, span ID and correlation ID, for Spring Boot's
     * {@code logging.pattern.correlation} (NFR-OPS-001: trace ID on every log line).
     */
    public static final String LOG_PATTERN = "[%X{traceId:-},%X{spanId:-},%X{correlation_id:-}] ";

    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._:\\-]{1,128}");

    private CorrelationId() {
    }

    /** The current correlation ID, or empty outside a request or {@link #callWith} block. */
    public static Optional<String> current() {
        return Optional.ofNullable(MDC.get(MDC_KEY));
    }

    /** A new random correlation ID. */
    public static String newId() {
        return UUID.randomUUID().toString();
    }

    /**
     * {@code true} when {@code candidate} is safe to log and forward: 1 to 128 characters of
     * letters, digits, {@code . _ : -}. Anything else (spaces, line breaks, oversize) is replaced.
     */
    public static boolean isValid(String candidate) {
        return candidate != null && SAFE.matcher(candidate).matches();
    }

    /** Calls {@code work} with {@code id} (a new one when invalid) as the correlation ID, then restores the previous one. */
    public static <T> T callWith(String id, Supplier<T> work) {
        Objects.requireNonNull(work, "work");
        String previous = MDC.get(MDC_KEY);
        MDC.put(MDC_KEY, isValid(id) ? id : newId());
        try {
            return work.get();
        } finally {
            restore(MDC_KEY, previous);
        }
    }

    /** Runs {@code work} with {@code id} (a new one when invalid) as the correlation ID, then restores the previous one. */
    public static void runWith(String id, Runnable work) {
        Objects.requireNonNull(work, "work");
        callWith(id, () -> {
            work.run();
            return null;
        });
    }

    static void restore(String key, String previous) {
        if (previous == null) {
            MDC.remove(key);
        } else {
            MDC.put(key, previous);
        }
    }
}
