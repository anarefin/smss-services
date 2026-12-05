package com.smss.chassis.idempotency;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.auth.CallerIdentities;
import com.smss.chassis.auth.CallerIdentity;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.Problem;
import com.smss.chassis.problem.ProblemCodes;
import com.smss.chassis.problem.ProblemMessages;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import org.springframework.util.ClassUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;
import tools.jackson.databind.ObjectMapper;

/**
 * Servlet filter a service registers to enforce §18.1 Idempotency-Key on every state-changing request
 * (by default every POST and PATCH):
 * <ul>
 *   <li>no header, or a header that is not a UUID: 400 problem+json {@code IDEMPOTENCY_KEY_REQUIRED},
 *       the handler does not run;</li>
 *   <li>first request: the handler runs once and its status, content type and body are stored with a
 *       hash of method, path, query and body ({@link IdempotencyStore#runOnce});</li>
 *   <li>replay with the same request: the stored response is sent with header
 *       {@value #REPLAYED_HEADER}: {@code true}, the handler does not run;</li>
 *   <li>the same key with another method, path, query or body, or from another principal (the
 *       verified token's subject, {@link CallerIdentities}; no token counts as its own principal): 409
 *       problem+json {@code IDEMPOTENCY_CONFLICT}; a stored response is never replayed to another
 *       principal;</li>
 *   <li>a body over the configured cap ({@link #DEFAULT_MAX_BODY_BYTES} by default): 413
 *       problem+json {@code REQUEST_TOO_LARGE}, the handler does not run. A declared Content-Length
 *       over the cap is refused before reading; otherwise at most cap + 1 bytes are read;</li>
 *   <li>{@code multipart/*}: the body is not buffered (the container must still parse the parts), so
 *       it is not part of the request hash; a Content-Length over the multipart cap
 *       ({@link #DEFAULT_MAX_MULTIPART_BODY_BYTES} by default) is 413 {@code REQUEST_TOO_LARGE}, and
 *       a multipart body without Content-Length is bounded by the container's multipart limits
 *       ({@code spring.servlet.multipart.max-request-size}).</li>
 * </ul>
 * Order it after the filter that sets {@link com.smss.chassis.tenant.TenantContext} from the token
 * (smss-chassis#08): keys are scoped per MFI and the store refuses to work without a tenant. Exclude
 * tenant-less endpoints, such as {@code POST /events} (the inbox de-duplicates those), with the
 * {@code applies} predicate. Only status, content type and body are replayed, not other headers.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#06")
public class IdempotencyFilter extends OncePerRequestFilter {

    /** Response header marking a replayed response. */
    public static final String REPLAYED_HEADER = "Idempotent-Replayed";

    /** [Default] cap on a buffered (non-multipart) request body: 1 MiB; configurable. */
    public static final int DEFAULT_MAX_BODY_BYTES = 1024 * 1024;

    /** [Default] cap on the declared Content-Length of a {@code multipart/*} request: 10 MiB; configurable. */
    public static final int DEFAULT_MAX_MULTIPART_BODY_BYTES = 10 * 1024 * 1024;

    private static final boolean SECURITY_PRESENT = ClassUtils.isPresent(
            "org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken",
            IdempotencyFilter.class.getClassLoader());

    private final IdempotencyStore store;
    private final ProblemMessages messages;
    private final ObjectMapper json;
    private final Predicate<HttpServletRequest> applies;
    private final int maxBodyBytes;
    private final int maxMultipartBodyBytes;

    /** Applies to every POST and PATCH ({@link #isStateChanging}). */
    public IdempotencyFilter(IdempotencyStore store, ProblemMessages messages, ObjectMapper json) {
        this(store, messages, json, IdempotencyFilter::isStateChanging);
    }

    /** Applies to the requests {@code applies} accepts, for example POST/PATCH except {@code /events}. */
    public IdempotencyFilter(IdempotencyStore store, ProblemMessages messages, ObjectMapper json,
                             Predicate<HttpServletRequest> applies) {
        this(store, messages, json, applies, DEFAULT_MAX_BODY_BYTES, DEFAULT_MAX_MULTIPART_BODY_BYTES);
    }

    /**
     * As {@link #IdempotencyFilter(IdempotencyStore, ProblemMessages, ObjectMapper, Predicate)} with
     * configured body caps in bytes (each 1 .. {@code Integer.MAX_VALUE - 8}).
     */
    public IdempotencyFilter(IdempotencyStore store, ProblemMessages messages, ObjectMapper json,
                             Predicate<HttpServletRequest> applies, int maxBodyBytes, int maxMultipartBodyBytes) {
        this.maxBodyBytes = requireCap("maxBodyBytes", maxBodyBytes);
        this.maxMultipartBodyBytes = requireCap("maxMultipartBodyBytes", maxMultipartBodyBytes);
        this.store = Objects.requireNonNull(store, "store");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.json = Objects.requireNonNull(json, "json");
        this.applies = Objects.requireNonNull(applies, "applies");
    }

    /** The default scope: POST and PATCH. */
    public static boolean isStateChanging(HttpServletRequest request) {
        return "POST".equalsIgnoreCase(request.getMethod()) || "PATCH".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !applies.test(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        UUID key = parseKey(request.getHeader(IdempotencyStore.HEADER));
        if (key == null) {
            writeProblem(request, response, 400, ProblemCodes.IDEMPOTENCY_KEY_REQUIRED);
            return;
        }
        boolean multipart = isMultipart(request);
        int cap = multipart ? maxMultipartBodyBytes : maxBodyBytes;
        if (request.getContentLengthLong() > cap) {
            writeProblem(request, response, 413, ProblemCodes.REQUEST_TOO_LARGE);
            return;
        }
        byte[] body = multipart ? null : request.getInputStream().readNBytes(cap + 1);
        if (body != null && body.length > cap) {
            writeProblem(request, response, 413, ProblemCodes.REQUEST_TOO_LARGE);
            return;
        }
        HttpServletRequest replayable = multipart ? request : new CachedBodyRequest(request, body);
        ContentCachingResponseWrapper captured = new ContentCachingResponseWrapper(response);
        AtomicBoolean ran = new AtomicBoolean();
        StoredResponse result;
        try {
            result = store.runOnce(key, requestHash(request, principal(), body), () -> {
                ran.set(true);
                try {
                    chain.doFilter(replayable, captured);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                } catch (ServletException e) {
                    throw new HandlerFailure(e);
                }
                return new StoredResponse(captured.getStatus(), captured.getContentType(),
                        captured.getContentAsByteArray());
            });
        } catch (UncheckedIOException e) {
            throw e.getCause();
        } catch (HandlerFailure e) {
            throw (ServletException) e.getCause();
        } catch (ApiProblemException e) {
            writeProblem(request, response, e.problem().status(), e.problem().code());
            return;
        }
        if (ran.get()) {
            captured.copyBodyToResponse(); // only after the stored response committed
            return;
        }
        response.setStatus(result.status());
        if (result.contentType() != null) {
            response.setContentType(result.contentType());
        }
        response.setHeader(REPLAYED_HEADER, "true");
        byte[] stored = result.body();
        response.setContentLength(stored.length);
        response.getOutputStream().write(stored);
    }

    private static UUID parseKey(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        try {
            UUID key = UUID.fromString(header.trim());
            return key.toString().equalsIgnoreCase(header.trim()) ? key : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static int requireCap(String name, int cap) {
        if (cap < 1 || cap > Integer.MAX_VALUE - 8) {
            throw new IllegalArgumentException(name + " must be between 1 and " + (Integer.MAX_VALUE - 8) + ": " + cap);
        }
        return cap;
    }

    private static boolean isMultipart(HttpServletRequest request) {
        String type = request.getContentType();
        return type != null && type.trim().toLowerCase(Locale.ROOT).startsWith("multipart/");
    }

    /** The verified token's subject, or "" without one (or without Spring Security on the classpath). */
    private static String principal() {
        if (!SECURITY_PRESENT) {
            return "";
        }
        return CallerIdentities.current().map(CallerIdentity::subject).orElse("");
    }

    /**
     * SHA-256 over principal, method, path, query and body (a fixed marker for multipart): another
     * principal, endpoint or body with the same key conflicts.
     */
    private static String requestHash(HttpServletRequest request, String principal, byte[] body) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            String query = request.getQueryString();
            String target = "principal " + principal.length() + ":" + principal + "\n"
                    + request.getMethod().toUpperCase(Locale.ROOT) + " " + request.getRequestURI()
                    + (query == null ? "" : "?" + query) + "\n";
            sha.update(target.getBytes(StandardCharsets.UTF_8));
            sha.update(body == null ? "multipart/*".getBytes(StandardCharsets.UTF_8) : body);
            return HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void writeProblem(HttpServletRequest request, HttpServletResponse response, int status, String code)
            throws IOException {
        Locale locale = request.getHeader("Accept-Language") == null ? ProblemMessages.ENGLISH
                : ProblemMessages.select(Collections.list(request.getLocales()));
        Problem problem = messages.complete(
                new Problem(null, null, status, null, request.getRequestURI(), code, null, null), locale);
        byte[] bytes = json.writeValueAsBytes(problem.toWireMap());
        response.setStatus(status);
        response.setContentType(Problem.MEDIA_TYPE);
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
    }

    /** Carries a checked {@link ServletException} out of the handler supplier. */
    private static final class HandlerFailure extends RuntimeException {
        private static final long serialVersionUID = 1L;

        HandlerFailure(ServletException cause) {
            super(cause);
        }
    }

    /** The request with its body read once and served again to the handler. */
    private static final class CachedBodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        CachedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream in = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public int read() {
                    return in.read();
                }

                @Override
                public int read(byte[] b, int off, int len) {
                    return in.read(b, off, len);
                }

                @Override
                public boolean isFinished() {
                    return in.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException("async read is not supported");
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            String encoding = getCharacterEncoding();
            Charset charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
            return new BufferedReader(new InputStreamReader(getInputStream(), charset));
        }

        @Override
        public int getContentLength() {
            return body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }
    }
}
