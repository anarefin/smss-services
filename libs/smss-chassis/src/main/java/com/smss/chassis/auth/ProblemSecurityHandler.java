package com.smss.chassis.auth;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.problem.Problem;
import com.smss.chassis.problem.ProblemCodes;
import com.smss.chassis.problem.ProblemMessages;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.json.JsonMapper;

/**
 * Answers rejected requests from the security filter chain as RFC 9457 problem+json (§18.1):
 * missing, invalid, expired or foreign-realm token 401 {@code UNAUTHENTICATED} (with
 * {@code WWW-Authenticate: Bearer}), authenticated but not allowed 403 {@code FORBIDDEN}. Title and
 * detail follow Accept-Language like {@code ProblemAdvice}; the body never says why a token failed.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#08")
public class ProblemSecurityHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ProblemMessages messages;

    /** Chassis message catalogue. */
    public ProblemSecurityHandler() {
        this(new ProblemMessages());
    }

    /** With the service's own message bundles. */
    public ProblemSecurityHandler(ProblemMessages messages) {
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        write(request, response, 401, ProblemCodes.UNAUTHENTICATED);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
            throws IOException {
        write(request, response, 403, ProblemCodes.FORBIDDEN);
    }

    /** Writes a problem with {@code status} and {@code code}, title and detail from the catalogue. */
    protected void write(HttpServletRequest request, HttpServletResponse response, int status, String code)
            throws IOException {
        Problem problem = messages.complete(
                new Problem(null, null, status, null, request.getRequestURI(), code, null, null), locale(request));
        response.setStatus(status);
        response.setContentType(Problem.MEDIA_TYPE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getOutputStream().write(JSON.writeValueAsBytes(problem.toWireMap()));
        response.flushBuffer();
    }

    private static Locale locale(HttpServletRequest request) {
        if (request.getHeader(HttpHeaders.ACCEPT_LANGUAGE) == null) {
            return ProblemMessages.ENGLISH;
        }
        return ProblemMessages.select(Collections.list(request.getLocales()));
    }
}
