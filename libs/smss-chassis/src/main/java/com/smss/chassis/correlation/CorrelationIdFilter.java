package com.smss.chassis.correlation;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Inbound side of {@link CorrelationId}: takes the caller's {@value CorrelationId#HEADER} (or makes a
 * new one when missing or unsafe), puts it in the MDC for the request, echoes it on the response and
 * removes it afterwards. When no tracer has set a {@code traceId} in the MDC (Micrometer Tracing does
 * so in a Boot service), the trace ID of a W3C {@code traceparent} header is used for the request's
 * log lines, so logs still carry the trace ID. {@code ServiceSecurity.apply} registers this filter
 * first in the security chain, so rejected requests are logged with it too.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#08")
public class CorrelationIdFilter extends OncePerRequestFilter {

    /** W3C Trace Context header. */
    public static final String TRACEPARENT = "traceparent";

    private static final Pattern TRACEPARENT_FORMAT =
            Pattern.compile("^[0-9a-f]{2}-([0-9a-f]{32})-([0-9a-f]{16})-[0-9a-f]{2}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String given = request.getHeader(CorrelationId.HEADER);
        String id = CorrelationId.isValid(given) ? given : CorrelationId.newId();
        String previousId = MDC.get(CorrelationId.MDC_KEY);
        String previousTrace = MDC.get(CorrelationId.TRACE_ID_MDC_KEY);
        String previousSpan = MDC.get(CorrelationId.SPAN_ID_MDC_KEY);
        MDC.put(CorrelationId.MDC_KEY, id);
        if (previousTrace == null) {
            Matcher m = TRACEPARENT_FORMAT.matcher(String.valueOf(request.getHeader(TRACEPARENT)));
            if (m.matches()) {
                MDC.put(CorrelationId.TRACE_ID_MDC_KEY, m.group(1));
                MDC.put(CorrelationId.SPAN_ID_MDC_KEY, m.group(2));
            }
        }
        response.setHeader(CorrelationId.HEADER, id);
        try {
            chain.doFilter(request, response);
        } finally {
            CorrelationId.restore(CorrelationId.MDC_KEY, previousId);
            if (previousTrace == null) {
                CorrelationId.restore(CorrelationId.TRACE_ID_MDC_KEY, null);
                CorrelationId.restore(CorrelationId.SPAN_ID_MDC_KEY, previousSpan);
            }
        }
    }
}
