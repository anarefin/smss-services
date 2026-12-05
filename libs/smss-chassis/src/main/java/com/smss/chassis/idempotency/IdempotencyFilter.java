package com.smss.chassis.idempotency;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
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
 *   <li>the same key with another method, path, query or body: 409 problem+json
 *       {@code IDEMPOTENCY_CONFLICT}.</li>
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

    private final IdempotencyStore store;
    private final ProblemMessages messages;
    private final ObjectMapper json;
    private final Predicate<HttpServletRequest> applies;

    /** Applies to every POST and PATCH ({@link #isStateChanging}). */
    public IdempotencyFilter(IdempotencyStore store, ProblemMessages messages, ObjectMapper json) {
        this(store, messages, json, IdempotencyFilter::isStateChanging);
    }

    /** Applies to the requests {@code applies} accepts, for example POST/PATCH except {@code /events}. */
    public IdempotencyFilter(IdempotencyStore store, ProblemMessages messages, ObjectMapper json,
                             Predicate<HttpServletRequest> applies) {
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
        byte[] body = request.getInputStream().readAllBytes();
        HttpServletRequest replayable = new CachedBodyRequest(request, body);
        ContentCachingResponseWrapper captured = new ContentCachingResponseWrapper(response);
        AtomicBoolean ran = new AtomicBoolean();
        StoredResponse result;
        try {
            result = store.runOnce(key, requestHash(request, body), () -> {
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

    /** SHA-256 over method, path, query and body: another endpoint or body with the same key conflicts. */
    private static String requestHash(HttpServletRequest request, byte[] body) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            String query = request.getQueryString();
            String target = request.getMethod().toUpperCase(Locale.ROOT) + " " + request.getRequestURI()
                    + (query == null ? "" : "?" + query) + "\n";
            sha.update(target.getBytes(StandardCharsets.UTF_8));
            sha.update(body);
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
